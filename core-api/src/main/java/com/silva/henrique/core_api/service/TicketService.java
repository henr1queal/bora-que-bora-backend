package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.companymember.CompanyMemberRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.ticket.Ticket;
import com.silva.henrique.core_api.domain.ticket.TicketRepository;
import com.silva.henrique.core_api.domain.ticket.TicketStatus;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.ticket.TicketPdfData;
import com.silva.henrique.core_api.ticket.TicketPdfService;
import com.silva.henrique.core_api.web.dto.TicketOutput;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class TicketService {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter
            .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(new Locale("pt", "BR"))
            .withZone(ZoneId.of("America/Sao_Paulo"));

    private final TicketRepository ticketRepository;
    private final EventRepository eventRepository;
    private final TicketTypeRepository ticketTypeRepository;
    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final CompanyMemberRepository companyMemberRepository;
    private final TicketPdfService ticketPdfService;
    private final String frontendOrigin;

    public TicketService(TicketRepository ticketRepository, EventRepository eventRepository,
                          TicketTypeRepository ticketTypeRepository, UserRepository userRepository,
                          CompanyRepository companyRepository, CompanyMemberRepository companyMemberRepository,
                          TicketPdfService ticketPdfService, @Value("${app.frontend-origin}") String frontendOrigin) {
        this.ticketRepository = ticketRepository;
        this.eventRepository = eventRepository;
        this.ticketTypeRepository = ticketTypeRepository;
        this.userRepository = userRepository;
        this.companyRepository = companyRepository;
        this.companyMemberRepository = companyMemberRepository;
        this.ticketPdfService = ticketPdfService;
        this.frontendOrigin = frontendOrigin;
    }

    /** Idempotente — reentrega do evento Kafka order-paid não duplica os ingressos. */
    @Transactional
    public void generateForOrder(UUID orderId, UUID eventId, UUID ticketTypeId, UUID batchId, UUID buyerUserId,
                                  int quantity) {
        if (ticketRepository.existsByOrderId(orderId)) {
            return;
        }
        for (int sequence = 1; sequence <= quantity; sequence++) {
            Ticket ticket = new Ticket(orderId, eventId, ticketTypeId, batchId, buyerUserId, sequence, generateCode());
            ticketRepository.save(ticket);
        }
    }

    /** Dono ou equipe autorizada da empresa do evento. Update atômico — concorrência na portaria não valida 2x. */
    @Transactional
    public void checkin(String code, UUID currentUserId) {
        Ticket ticket = ticketRepository.findByCode(code)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ingresso não encontrado."));

        Event event = eventRepository.findById(ticket.getEventId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        requireOwnerOrStaff(event.getCompanyId(), currentUserId);

        if (ticketRepository.markUsedIfValid(code, currentUserId) == 0) {
            Ticket current = ticketRepository.findByCode(code).orElseThrow();
            if (current.getStatus() == TicketStatus.USED) {
                throw new ResponseStatusException(CONFLICT, "Ingresso já foi utilizado.");
            }
            throw new ResponseStatusException(CONFLICT, "Ingresso cancelado — não é válido pra entrada.");
        }
    }

    @Transactional
    public void cancelForOrder(UUID orderId) {
        ticketRepository.cancelAllByOrderId(orderId);
    }

    @Transactional
    public void cancelForEvent(UUID eventId) {
        ticketRepository.cancelAllByEventId(eventId);
    }

    public List<TicketOutput> listForOrder(UUID orderId, UUID currentUserId) {
        List<Ticket> tickets = ticketRepository.findByOrderIdOrderBySequenceInOrder(orderId);
        if (!tickets.isEmpty() && !tickets.get(0).getBuyerUserId().equals(currentUserId)) {
            throw new AccessDeniedException("Você não é o comprador deste pedido.");
        }
        return tickets.stream().map(this::toOutput).toList();
    }

    public byte[] getPdf(UUID ticketId, UUID currentUserId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ingresso não encontrado."));
        if (!ticket.getBuyerUserId().equals(currentUserId)) {
            throw new AccessDeniedException("Você não é o dono deste ingresso.");
        }

        Event event = eventRepository.findById(ticket.getEventId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        TicketType ticketType = ticketTypeRepository.findById(ticket.getTicketTypeId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Tipo de ingresso não encontrado."));
        User buyer = userRepository.findById(ticket.getBuyerUserId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Comprador não encontrado."));
        int totalInOrder = ticketRepository.findByOrderIdOrderBySequenceInOrder(ticket.getOrderId()).size();

        String location = (event.getStreet() != null && !event.getStreet().isBlank() ? event.getStreet() + " — " : "")
                + event.getCity() + "/" + event.getState();

        TicketPdfData data = new TicketPdfData(
                ticket.getCode(),
                frontendOrigin + "/t/" + ticket.getCode(),
                event.getName(),
                DATE_TIME_FORMATTER.format(event.getStartsAt()),
                location,
                ticketType.getName(),
                buyer.getName(),
                ticket.getSequenceInOrder(),
                totalInOrder);

        return ticketPdfService.generate(data);
    }

    private void requireOwnerOrStaff(UUID companyId, UUID currentUserId) {
        boolean isOwner = companyRepository.findById(companyId).map(c -> c.isOwnedBy(currentUserId)).orElse(false);
        boolean isStaff = companyMemberRepository.existsByCompanyIdAndUserIdAndStatus(
                companyId, currentUserId, CompanyMemberStatus.ACTIVE);
        if (!isOwner && !isStaff) {
            throw new AccessDeniedException("Você não tem autorização pra validar ingressos deste evento.");
        }
    }

    private static String generateCode() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private TicketOutput toOutput(Ticket ticket) {
        return new TicketOutput(ticket.getId(), ticket.getOrderId(), ticket.getEventId(),
                ticket.getSequenceInOrder(), ticket.getCode(), ticket.getStatus(), ticket.getUsedAt());
    }
}
