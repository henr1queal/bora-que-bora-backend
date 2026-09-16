package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.ticket.Ticket;
import com.silva.henrique.core_api.domain.ticket.TicketRepository;
import com.silva.henrique.core_api.domain.ticket.TicketStatus;
import com.silva.henrique.core_api.domain.ticket.TicketTransfer;
import com.silva.henrique.core_api.domain.ticket.TicketTransferRepository;
import com.silva.henrique.core_api.domain.ticket.TicketTransferStatus;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.email.EmailService;
import com.silva.henrique.core_api.web.dto.TicketTransferDetailsOutput;
import com.silva.henrique.core_api.web.dto.TicketTransferOutput;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Transferência de titularidade ENTRE CONTAS — diferente da antiga edição de texto livre
 * (removida): agora exige que o destinatário tenha (ou crie) conta na plataforma e aceite
 * explicitamente. O ticket original vira TRANSFERRED (nunca mais valida na portaria com o QR
 * antigo) e um clone com novo código nasce vinculado à conta do novo titular.
 */
@Service
public class TicketTransferService {

    private static final Pattern FULL_NAME = Pattern.compile("^\\S+(\\s+\\S+)+$");

    private final TicketRepository ticketRepository;
    private final TicketTransferRepository ticketTransferRepository;
    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final TicketTypeRepository ticketTypeRepository;
    private final EmailService emailService;
    private final String frontendOrigin;

    public TicketTransferService(TicketRepository ticketRepository, TicketTransferRepository ticketTransferRepository,
                                  UserRepository userRepository, EventRepository eventRepository,
                                  TicketTypeRepository ticketTypeRepository, EmailService emailService,
                                  @Value("${app.frontend-origin}") String frontendOrigin) {
        this.ticketRepository = ticketRepository;
        this.ticketTransferRepository = ticketTransferRepository;
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.ticketTypeRepository = ticketTypeRepository;
        this.emailService = emailService;
        this.frontendOrigin = frontendOrigin.split(",")[0].strip();
    }

    @Transactional
    public TicketTransferOutput initiate(UUID ticketId, UUID currentUserId, String recipientEmail) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ingresso não encontrado."));
        requireCurrentHolder(ticket, currentUserId);
        if (ticket.getStatus() != TicketStatus.VALID) {
            throw new ResponseStatusException(CONFLICT, "Só é possível transferir um ingresso antes do check-in.");
        }

        Event event = eventRepository.findById(ticket.getEventId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        if (!event.isHolderNameChangeEnabled()) {
            throw new ResponseStatusException(CONFLICT, "A produtora deste evento não permite transferir titularidade.");
        }
        Integer cutoffHours = event.getHolderNameChangeCutoffHours();
        if (cutoffHours != null && Instant.now().isAfter(event.getStartsAt().minus(cutoffHours, ChronoUnit.HOURS))) {
            throw new ResponseStatusException(CONFLICT,
                    "Prazo para transferir titularidade expirou (até " + cutoffHours + "h antes do evento).");
        }
        if (ticketTransferRepository.existsByOriginalTicketIdAndStatus(ticketId, TicketTransferStatus.PENDING)) {
            throw new ResponseStatusException(CONFLICT,
                    "Já existe uma transferência pendente para este ingresso — cancele antes de criar outra.");
        }

        TicketTransfer transfer = new TicketTransfer(ticketId, currentUserId, recipientEmail.toLowerCase());
        try {
            // saveAndFlush (não save) — precisa que o INSERT rode AGORA, dentro deste try, pra um
            // duplo clique/duplo Enter concorrente (que passou pela checagem acima antes de ambos
            // commitarem) ser pego pelo índice único parcial em vez de virar 2 convites + 2 e-mails.
            ticketTransferRepository.saveAndFlush(transfer);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(CONFLICT,
                    "Já existe uma transferência pendente para este ingresso — cancele antes de criar outra.");
        }

        boolean recipientHasAccount = userRepository.existsByEmail(transfer.getRecipientEmail());
        String link = frontendOrigin + "/ingressos/transferencia/" + transfer.getToken();
        emailService.sendTicketTransferInvite(transfer.getRecipientEmail(), event.getName(), link, recipientHasAccount);

        return toOutput(transfer);
    }

    @Transactional
    public void accept(UUID token, UUID currentUserId) {
        TicketTransfer transfer = ticketTransferRepository.findByToken(token)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Convite de transferência não encontrado."));
        if (transfer.getStatus() != TicketTransferStatus.PENDING) {
            throw new ResponseStatusException(CONFLICT, "Este convite não está mais pendente.");
        }
        if (transfer.isExpired()) {
            throw new ResponseStatusException(CONFLICT, "Este convite expirou.");
        }

        User recipient = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Usuário não encontrado."));
        if (!recipient.getEmail().equalsIgnoreCase(transfer.getRecipientEmail())) {
            throw new AccessDeniedException("Este convite foi enviado para outro e-mail.");
        }
        if (!FULL_NAME.matcher(recipient.getName().trim()).matches()) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Sua conta precisa ter nome e sobrenome cadastrados antes de aceitar um ingresso transferido.");
        }

        Ticket original = ticketRepository.findById(transfer.getOriginalTicketId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ingresso não encontrado."));
        if (original.getStatus() != TicketStatus.VALID) {
            throw new ResponseStatusException(CONFLICT,
                    "Este ingresso não está mais disponível para transferência (já usado, cancelado ou já transferido).");
        }

        // Trava atômica — se um aceite concorrente (duplo clique/duplo Enter) já reivindicou este
        // convite entre a checagem de status lá em cima e aqui, essa chamada não afeta nenhuma
        // linha e paramos antes de clonar o ticket de novo (mesmo princípio de markUsedIfValid).
        if (ticketTransferRepository.markAcceptedIfPending(token) == 0) {
            throw new ResponseStatusException(CONFLICT, "Este convite não está mais pendente.");
        }

        // Hibernate agrupa o flush por tipo de operação (todo INSERT antes de todo UPDATE),
        // independente da ordem em que os métodos são chamados aqui — sem o flush explícito abaixo,
        // o INSERT do clone rodava ANTES do UPDATE que marca o original como TRANSFERRED, e os dois
        // ficavam "ativos" ao mesmo tempo pro índice único parcial (ux_tickets_order_sequence_active),
        // violando a constraint.
        Ticket clone = Ticket.cloneForTransfer(original, generateCode(), currentUserId, recipient.getName());
        original.transferTo(clone.getId());
        ticketRepository.saveAndFlush(original);
        ticketRepository.save(clone);

        userRepository.findById(transfer.getInitiatedByUserId())
                .ifPresent(initiator -> emailService.sendTicketTransferAccepted(initiator.getEmail(), recipient.getName()));
    }

    @Transactional
    public void cancel(UUID token, UUID currentUserId) {
        TicketTransfer transfer = ticketTransferRepository.findByToken(token)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Convite não encontrado."));
        if (!transfer.getInitiatedByUserId().equals(currentUserId)) {
            throw new AccessDeniedException("Você não iniciou esta transferência.");
        }
        if (transfer.getStatus() != TicketTransferStatus.PENDING) {
            throw new ResponseStatusException(CONFLICT, "Este convite não está mais pendente.");
        }
        transfer.cancel();
    }

    /** Público (posse do token) — a página de aceite precisa disso antes de qualquer sessão existir. */
    public TicketTransferDetailsOutput getPublicDetails(UUID token) {
        TicketTransfer transfer = ticketTransferRepository.findByToken(token)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Convite não encontrado."));
        Ticket ticket = ticketRepository.findById(transfer.getOriginalTicketId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ingresso não encontrado."));
        Event event = eventRepository.findById(ticket.getEventId()).orElse(null);
        TicketType ticketType = ticketTypeRepository.findById(ticket.getTicketTypeId()).orElse(null);
        boolean expired = transfer.isExpired();
        boolean canAccept = transfer.getStatus() == TicketTransferStatus.PENDING && !expired
                && ticket.getStatus() == TicketStatus.VALID;
        boolean recipientHasAccount = userRepository.existsByEmail(transfer.getRecipientEmail());

        return new TicketTransferDetailsOutput(event != null ? event.getName() : null,
                ticketType != null ? ticketType.getName() : null, transfer.getRecipientEmail(), recipientHasAccount,
                transfer.getStatus(), expired, canAccept);
    }

    private void requireCurrentHolder(Ticket ticket, UUID currentUserId) {
        UUID currentHolderId = ticket.getHolderUserId() != null ? ticket.getHolderUserId() : ticket.getBuyerUserId();
        if (!currentHolderId.equals(currentUserId)) {
            throw new AccessDeniedException("Você não é o titular deste ingresso.");
        }
    }

    private static String generateCode() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private TicketTransferOutput toOutput(TicketTransfer transfer) {
        return new TicketTransferOutput(transfer.getId(), transfer.getOriginalTicketId(), transfer.getRecipientEmail(),
                transfer.getStatus(), transfer.getExpiresAt());
    }
}
