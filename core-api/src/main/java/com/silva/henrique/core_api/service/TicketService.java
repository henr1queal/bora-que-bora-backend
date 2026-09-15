package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMember;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.eventstaff.EventStaff;
import com.silva.henrique.core_api.domain.eventstaff.EventStaffRepository;
import com.silva.henrique.core_api.domain.ticket.Ticket;
import com.silva.henrique.core_api.domain.ticket.TicketRepository;
import com.silva.henrique.core_api.domain.ticket.TicketStatus;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.ticket.TicketPdfData;
import com.silva.henrique.core_api.ticket.TicketPdfService;
import com.silva.henrique.core_api.web.dto.DoorControlTicketOutput;
import com.silva.henrique.core_api.web.dto.MyDoorControlEventOutput;
import com.silva.henrique.core_api.web.dto.TicketLookupOutput;
import com.silva.henrique.core_api.web.dto.TicketOutput;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private final EventStaffRepository eventStaffRepository;
    private final TicketPdfService ticketPdfService;
    private final String frontendOrigin;

    public TicketService(TicketRepository ticketRepository, EventRepository eventRepository,
                          TicketTypeRepository ticketTypeRepository, UserRepository userRepository,
                          CompanyRepository companyRepository, CompanyMemberRepository companyMemberRepository,
                          EventStaffRepository eventStaffRepository, TicketPdfService ticketPdfService,
                          @Value("${app.frontend-origin}") String frontendOrigin) {
        this.ticketRepository = ticketRepository;
        this.eventRepository = eventRepository;
        this.ticketTypeRepository = ticketTypeRepository;
        this.userRepository = userRepository;
        this.companyRepository = companyRepository;
        this.companyMemberRepository = companyMemberRepository;
        this.eventStaffRepository = eventStaffRepository;
        this.ticketPdfService = ticketPdfService;
        // FRONTEND_ORIGIN pode vir com várias origens separadas por vírgula (pro CORS do core-api
        // aceitar "com/sem www", por exemplo) — aqui só faz sentido UMA URL no QR code do ingresso.
        this.frontendOrigin = frontendOrigin.split(",")[0].strip();
    }

    /**
     * Idempotente — reentrega do evento order-paid não duplica os ingressos.
     * holderNames é opcional (pedidos antigos, ou payload corrompido): se vier nulo ou com tamanho
     * diferente da quantidade, cada ticket nasce sem holderName — a UI cai pro nome do comprador.
     */
    @Transactional
    public void generateForOrder(UUID orderId, UUID eventId, UUID ticketTypeId, UUID batchId, UUID buyerUserId,
                                  int quantity, String buyerCpfCnpj, List<String> holderNames) {
        if (ticketRepository.existsByOrderId(orderId)) {
            return;
        }
        boolean hasHolderNames = holderNames != null && holderNames.size() == quantity;
        for (int sequence = 1; sequence <= quantity; sequence++) {
            String holderName = hasHolderNames ? holderNames.get(sequence - 1) : null;
            Ticket ticket = new Ticket(orderId, eventId, ticketTypeId, batchId, buyerUserId, sequence,
                    generateCode(), buyerCpfCnpj, holderName);
            ticketRepository.save(ticket);
        }
    }

    /**
     * Só consulta — nunca valida. Usado pela portaria antes de confirmar entrada (fluxo em 2
     * etapas: escanear mostra os dados, um clique explícito no "Confirmar entrada" é que chama
     * checkin de verdade). Idempotente por natureza: pode ser chamado quantas vezes for escaneado o
     * mesmo QR sem nenhum efeito colateral, então nunca precisa de debounce no backend.
     */
    public TicketLookupOutput lookupByCode(String code, UUID currentUserId) {
        Ticket ticket = ticketRepository.findByCode(code)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ingresso não encontrado."));

        Event event = eventRepository.findById(ticket.getEventId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        requireOwnerOrStaff(event, currentUserId);

        TicketType ticketType = ticketTypeRepository.findById(ticket.getTicketTypeId()).orElse(null);
        User buyer = userRepository.findById(ticket.getBuyerUserId()).orElse(null);
        int totalInOrder = ticketRepository.findByOrderIdOrderBySequenceInOrder(ticket.getOrderId()).size();

        String holderName = ticket.getHolderName() != null && !ticket.getHolderName().isBlank()
                ? ticket.getHolderName() : (buyer != null ? buyer.getName() : null);

        return new TicketLookupOutput(
                holderName,
                buyer != null ? buyer.getName() : null,
                ticketType != null ? ticketType.getName() : null,
                ticket.getStatus(),
                ticket.getUsedAt(),
                ticket.getSequenceInOrder(),
                totalInOrder);
    }

    /**
     * Dono do evento OU CompanyMember ACTIVE com atribuição (EventStaff) especificamente pra este
     * evento — escopado por evento de propósito: um "revisor" designado pro show A não pode validar
     * ingresso do show B da mesma empresa, nem de outra empresa em que também seja equipe.
     * Update atômico — concorrência na portaria não valida 2x.
     */
    @Transactional
    public void checkin(String code, UUID currentUserId) {
        Ticket ticket = ticketRepository.findByCode(code)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ingresso não encontrado."));

        Event event = eventRepository.findById(ticket.getEventId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        requireOwnerOrStaff(event, currentUserId);

        if (!event.isGatesOpen()) {
            throw new ResponseStatusException(CONFLICT, "Portão fechado — abra o portão antes de validar ingressos.");
        }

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

    /** Se algum ingresso do pedido já foi validado na portaria — usado por OrderService pra barrar estorno. */
    public boolean hasUsedTicket(UUID orderId) {
        return ticketRepository.existsByOrderIdAndStatus(orderId, TicketStatus.USED);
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

    /**
     * Alterar titularidade depois da compra — só o próprio comprador, e só antes do check-in (ingresso
     * já USED representa quem de fato entrou no evento; renomear depois seria reescrever histórico).
     */
    @Transactional
    public TicketOutput updateHolderName(UUID ticketId, UUID currentUserId, String holderName) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ingresso não encontrado."));
        if (!ticket.getBuyerUserId().equals(currentUserId)) {
            throw new AccessDeniedException("Você não é o dono deste ingresso.");
        }
        if (ticket.getStatus() != TicketStatus.VALID) {
            throw new ResponseStatusException(CONFLICT, "Só é possível alterar o titular antes do check-in.");
        }

        Event event = eventRepository.findById(ticket.getEventId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        if (!event.isHolderNameChangeEnabled()) {
            throw new ResponseStatusException(CONFLICT, "A produtora deste evento não permite trocar o titular do ingresso.");
        }
        Integer cutoffHours = event.getHolderNameChangeCutoffHours();
        if (cutoffHours != null && Instant.now().isAfter(event.getStartsAt().minus(cutoffHours, ChronoUnit.HOURS))) {
            throw new ResponseStatusException(CONFLICT,
                    "Prazo para trocar o titular expirou (até " + cutoffHours + "h antes do evento).");
        }

        ticket.setHolderName(holderName);
        return toOutput(ticket);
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
        Company company = companyRepository.findById(event.getCompanyId()).orElse(null);
        int totalInOrder = ticketRepository.findByOrderIdOrderBySequenceInOrder(ticket.getOrderId()).size();

        String location = (event.getStreet() != null && !event.getStreet().isBlank() ? event.getStreet() + " — " : "")
                + event.getCity() + "/" + event.getState();

        String holderName = ticket.getHolderName() != null && !ticket.getHolderName().isBlank()
                ? ticket.getHolderName() : buyer.getName();

        TicketPdfData data = new TicketPdfData(
                ticket.getCode(),
                frontendOrigin + "/t/" + ticket.getCode(),
                event.getName(),
                DATE_TIME_FORMATTER.format(event.getStartsAt()),
                location,
                event.getAgeRating() != null ? event.getAgeRating().label() : null,
                ticketType.getName(),
                holderName,
                ticket.getSequenceInOrder(),
                totalInOrder,
                company != null ? company.getName() : null,
                company != null ? company.getDocument() : null);

        return ticketPdfService.generate(data);
    }

    /** Lista os ingressos do evento com nome/CPF do comprador, pra conferência na portaria. */
    public List<DoorControlTicketOutput> listForDoorControl(UUID eventId, UUID currentUserId, String query) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        requireOwnerOrStaff(event, currentUserId);

        List<Ticket> tickets = ticketRepository.findByEventIdOrderByCreatedAtAsc(eventId);
        Map<UUID, User> buyersById = new HashMap<>();
        for (Ticket ticket : tickets) {
            buyersById.computeIfAbsent(ticket.getBuyerUserId(), id -> userRepository.findById(id).orElse(null));
        }

        List<DoorControlTicketOutput> result = tickets.stream()
                .map(ticket -> {
                    User buyer = buyersById.get(ticket.getBuyerUserId());
                    String name = buyer == null ? "—" : buyer.getName();
                    return new DoorControlTicketOutput(ticket.getId(), name, ticket.getBuyerCpfCnpj(),
                            ticket.getHolderName(), ticket.getSequenceInOrder(), ticket.getStatus(), ticket.getUsedAt());
                })
                .toList();

        if (query == null || query.isBlank()) {
            return result;
        }

        String normalizedQuery = query.trim().toLowerCase();
        String digitsOnlyQuery = query.replaceAll("\\D", "");
        return result.stream()
                .filter(t -> t.buyerName().toLowerCase().contains(normalizedQuery)
                        || (t.holderName() != null && t.holderName().toLowerCase().contains(normalizedQuery))
                        || (!digitsOnlyQuery.isBlank() && t.buyerCpfCnpj() != null
                                && t.buyerCpfCnpj().replaceAll("\\D", "").contains(digitsOnlyQuery)))
                .toList();
    }

    /** Eventos em que o usuário logado pode fazer controle de portaria — dono ou equipe atribuída. */
    public List<MyDoorControlEventOutput> listMyDoorControlEvents(UUID currentUserId) {
        List<Event> events = new ArrayList<>();

        companyRepository.findByOwnerUserId(currentUserId)
                .ifPresent(company -> events.addAll(eventRepository.findByCompanyId(company.getId())));

        List<UUID> memberIds = companyMemberRepository.findByUserIdAndStatus(currentUserId, CompanyMemberStatus.ACTIVE)
                .stream().map(CompanyMember::getId).toList();
        for (UUID memberId : memberIds) {
            for (EventStaff assignment : eventStaffRepository.findByCompanyMemberId(memberId)) {
                eventRepository.findById(assignment.getEventId())
                        .filter(event -> events.stream().noneMatch(e -> e.getId().equals(event.getId())))
                        .ifPresent(events::add);
            }
        }

        return events.stream()
                .map(event -> {
                    String companyName = companyRepository.findById(event.getCompanyId())
                            .map(Company::getName).orElse("Empresa");
                    return new MyDoorControlEventOutput(event.getId(), event.getName(), companyName, event.getStartsAt());
                })
                .toList();
    }

    private void requireOwnerOrStaff(Event event, UUID currentUserId) {
        boolean isOwner = companyRepository.findById(event.getCompanyId()).map(c -> c.isOwnedBy(currentUserId)).orElse(false);
        boolean isStaff = companyMemberRepository
                .findByCompanyIdAndUserIdAndStatus(event.getCompanyId(), currentUserId, CompanyMemberStatus.ACTIVE)
                .map(member -> eventStaffRepository.existsByEventIdAndCompanyMemberId(event.getId(), member.getId()))
                .orElse(false);
        if (!isOwner && !isStaff && !CurrentUser.isRoot()) {
            throw new AccessDeniedException("Você não tem autorização pra validar ingressos deste evento.");
        }
    }

    private static String generateCode() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private TicketOutput toOutput(Ticket ticket) {
        return new TicketOutput(ticket.getId(), ticket.getOrderId(), ticket.getEventId(),
                ticket.getSequenceInOrder(), ticket.getCode(), ticket.getHolderName(), ticket.getStatus(),
                ticket.getUsedAt());
    }
}
