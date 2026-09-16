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
import com.silva.henrique.core_api.web.dto.TicketCheckinHistoryOutput;
import com.silva.henrique.core_api.web.dto.TicketLookupOutput;
import com.silva.henrique.core_api.web.dto.TicketOutput;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
        int totalInOrder = countDistinctSequencesInOrder(ticket.getOrderId());

        String effectiveHolderName = effectiveHolderName(ticket);
        String holderName = effectiveHolderName != null && !effectiveHolderName.isBlank()
                ? effectiveHolderName : (buyer != null ? buyer.getName() : null);

        return new TicketLookupOutput(
                holderName,
                buyer != null ? buyer.getName() : null,
                ticketType != null ? ticketType.getName() : null,
                ticket.getStatus(),
                ticket.getUsedAt(),
                ticket.getSequenceInOrder(),
                totalInOrder,
                ticket.getTransferredAt());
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
            if (current.getStatus() == TicketStatus.TRANSFERRED) {
                throw new ResponseStatusException(CONFLICT, transferredMessage(current));
            }
            throw new ResponseStatusException(CONFLICT, "Ingresso cancelado — não é válido pra entrada.");
        }
    }

    /** QR antigo pós-transferência nunca mais entra — a portaria vê pra quem e quando foi transferido. */
    private String transferredMessage(Ticket ticket) {
        String newHolderName = effectiveHolderName(ticket);
        String when = ticket.getTransferredAt() != null ? DATE_TIME_FORMATTER.format(ticket.getTransferredAt()) : null;
        StringBuilder message = new StringBuilder("Este ingresso foi transferido");
        if (when != null) {
            message.append(" em ").append(when);
        }
        if (newHolderName != null && !newHolderName.isBlank()) {
            message.append(" para ").append(newHolderName);
        }
        message.append(" — peça o novo QR code pra validar a entrada.");
        return message.toString();
    }

    @Transactional
    public void cancelForOrder(UUID orderId) {
        ticketRepository.cancelAllByOrderId(orderId);
    }

    /** Se algum ingresso do pedido já foi validado na portaria — usado por OrderService pra barrar estorno. */
    public boolean hasUsedTicket(UUID orderId) {
        return ticketRepository.existsByOrderIdAndStatus(orderId, TicketStatus.USED);
    }

    /**
     * Se algum ingresso do pedido já foi transferido pra outra conta — usado por OrderService pra
     * barrar estorno. Sem isso, o comprador original poderia transferir o ingresso e, em seguida,
     * pedir estorno do mesmo pedido, cancelando o ingresso de quem recebeu sem que soubesse.
     */
    public boolean hasTransferredTicket(UUID orderId) {
        return ticketRepository.existsByOrderIdAndStatus(orderId, TicketStatus.TRANSFERRED);
    }

    @Transactional
    public void cancelForEvent(UUID eventId) {
        ticketRepository.cancelAllByEventId(eventId);
    }

    /** Se algum ingresso do evento já foi validado na portaria — usado por EventService pra barrar cancelamento. */
    public boolean hasUsedTicketForEvent(UUID eventId) {
        return ticketRepository.existsByEventIdAndStatus(eventId, TicketStatus.USED);
    }

    /**
     * "Meus pedidos" do comprador — nunca mostra o clone de uma transferência aceita (esse ticket
     * agora pertence à conta de quem recebeu; ver listReceivedByHolder). O ticket original continua
     * aparecendo aqui, só que com status TRANSFERRED e o nome do novo titular, por transparência.
     * Suporta cadeias de repasse de qualquer profundidade (A→B→C...) — sempre exatamente uma linha
     * por sequência comprada, nunca o clone que está atualmente com outra conta.
     */
    public List<TicketOutput> listForOrder(UUID orderId, UUID currentUserId) {
        List<Ticket> tickets = ticketRepository.findByOrderIdOrderBySequenceInOrder(orderId);
        if (!tickets.isEmpty() && !tickets.get(0).getBuyerUserId().equals(currentUserId)) {
            throw new AccessDeniedException("Você não é o comprador deste pedido.");
        }
        Map<Integer, List<Ticket>> bySequence = tickets.stream()
                .collect(Collectors.groupingBy(Ticket::getSequenceInOrder));
        return bySequence.keySet().stream()
                .sorted()
                .map(sequence -> resolveDisplayTicket(bySequence.get(sequence)))
                .map(ticket -> toOutput(ticket, currentUserId))
                .toList();
    }

    /**
     * Acha a "ponta" da cadeia de repasse (sem supersededByTicketId — sempre existe exatamente uma).
     * Se a ponta nunca foi transferida (holderUserId nulo), ela é o próprio ticket do comprador,
     * mostra ela. Se já foi transferida (não importa quantos saltos), a ponta pertence a outra
     * conta — mostra em vez disso o elo imediatamente anterior (o que virou TRANSFERRED), cujo
     * effectiveHolderName já resolve o nome do titular atual.
     */
    private Ticket resolveDisplayTicket(List<Ticket> chain) {
        Ticket tail = chain.stream()
                .filter(t -> t.getSupersededByTicketId() == null)
                .findFirst()
                .orElseThrow();
        if (tail.getHolderUserId() == null) {
            return tail;
        }
        return chain.stream()
                .filter(t -> tail.getId().equals(t.getSupersededByTicketId()))
                .findFirst()
                .orElse(tail);
    }

    /** Ingressos recebidos por transferência de outra conta — não pertencem a nenhum pedido do usuário logado. */
    public List<TicketOutput> listReceivedByHolder(UUID currentUserId) {
        return ticketRepository.findByHolderUserIdOrderByCreatedAtDesc(currentUserId).stream()
                .map(ticket -> toOutput(ticket, currentUserId))
                .toList();
    }

    public byte[] getPdf(UUID ticketId, UUID currentUserId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Ingresso não encontrado."));
        boolean isBuyer = ticket.getBuyerUserId().equals(currentUserId);
        boolean isHolder = ticket.getHolderUserId() != null && ticket.getHolderUserId().equals(currentUserId);
        if (!isBuyer && !isHolder) {
            throw new AccessDeniedException("Você não é o dono deste ingresso.");
        }

        Event event = eventRepository.findById(ticket.getEventId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        TicketType ticketType = ticketTypeRepository.findById(ticket.getTicketTypeId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Tipo de ingresso não encontrado."));
        User buyer = userRepository.findById(ticket.getBuyerUserId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Comprador não encontrado."));
        Company company = companyRepository.findById(event.getCompanyId()).orElse(null);
        int totalInOrder = countDistinctSequencesInOrder(ticket.getOrderId());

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

    /**
     * Lista os ingressos do evento com nome/CPF do comprador, pra conferência na portaria. Nunca
     * inclui um ticket TRANSFERRED — o QR antigo não é mais válido pra entrada, então não faz
     * sentido nem aparecer na lista (só confundiria a contagem "X de Y validados" e a busca).
     */
    public List<DoorControlTicketOutput> listForDoorControl(UUID eventId, UUID currentUserId, String query) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        requireOwnerOrStaff(event, currentUserId);

        List<Ticket> tickets = ticketRepository.findByEventIdOrderByCreatedAtAsc(eventId).stream()
                .filter(t -> t.getStatus() != TicketStatus.TRANSFERRED)
                .toList();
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

    /**
     * Histórico de validações já feitas neste evento — busca por titular/comprador, mostra quem da
     * equipe validou cada uma. Não existe uma tabela de auditoria separada: o único registro de
     * quem validou é o próprio par usedAt/usedByUserId gravado atomicamente em markUsedIfValid.
     */
    public List<TicketCheckinHistoryOutput> listCheckinHistory(UUID eventId, UUID currentUserId, String query) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
        requireOwnerOrStaff(event, currentUserId);

        List<Ticket> usedTickets = ticketRepository.findByEventIdOrderByCreatedAtAsc(eventId).stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.USED)
                .toList();

        Set<UUID> userIds = Stream.concat(
                        usedTickets.stream().map(Ticket::getBuyerUserId),
                        usedTickets.stream().map(Ticket::getUsedByUserId).filter(id -> id != null))
                .collect(Collectors.toSet());
        Map<UUID, String> namesById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getName));

        List<TicketCheckinHistoryOutput> result = usedTickets.stream()
                .sorted(Comparator.comparing(Ticket::getUsedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(ticket -> {
                    String buyerName = namesById.getOrDefault(ticket.getBuyerUserId(), "—");
                    String holderName = ticket.getHolderName() != null && !ticket.getHolderName().isBlank()
                            ? ticket.getHolderName() : buyerName;
                    String validatedByName = ticket.getUsedByUserId() != null
                            ? namesById.getOrDefault(ticket.getUsedByUserId(), "—") : "—";
                    return new TicketCheckinHistoryOutput(ticket.getId(), holderName, buyerName,
                            ticket.getSequenceInOrder(), ticket.getUsedAt(), validatedByName);
                })
                .toList();

        if (query == null || query.isBlank()) {
            return result;
        }
        String normalizedQuery = query.trim().toLowerCase();
        return result.stream()
                .filter(t -> t.holderName().toLowerCase().contains(normalizedQuery)
                        || t.buyerName().toLowerCase().contains(normalizedQuery))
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

    /**
     * Depois de uma transferência aceita, o holderName "de verdade" é o do titular atual, não o do
     * ticket superado — anda a cadeia inteira (A→B→C...) até achar a ponta, pra sempre devolver
     * quem é o titular AGORA, não importa quantos saltos de repasse aconteceram no meio.
     */
    private String effectiveHolderName(Ticket ticket) {
        Ticket current = ticket;
        while (current.getStatus() == TicketStatus.TRANSFERRED && current.getSupersededByTicketId() != null) {
            Ticket next = ticketRepository.findById(current.getSupersededByTicketId()).orElse(null);
            if (next == null) {
                break;
            }
            current = next;
        }
        return current.getHolderName();
    }

    /**
     * Uma transferência clona o ticket mantendo o mesmo (orderId, sequenceInOrder) do original —
     * contar linhas simplesmente inflaria o total. Sequência distinta = quantidade real do pedido.
     */
    private int countDistinctSequencesInOrder(UUID orderId) {
        return (int) ticketRepository.findByOrderIdOrderBySequenceInOrder(orderId).stream()
                .map(Ticket::getSequenceInOrder)
                .distinct()
                .count();
    }

    /** "mine" nunca vaza o ID de outra conta pro frontend — só a comparação já resolvida aqui. */
    private TicketOutput toOutput(Ticket ticket, UUID currentUserId) {
        UUID effectiveHolderId = ticket.getHolderUserId() != null ? ticket.getHolderUserId() : ticket.getBuyerUserId();
        boolean mine = effectiveHolderId.equals(currentUserId);
        return new TicketOutput(ticket.getId(), ticket.getOrderId(), ticket.getEventId(),
                ticket.getSequenceInOrder(), ticket.getCode(), effectiveHolderName(ticket), ticket.getStatus(),
                ticket.getUsedAt(), ticket.getTransferredAt(), mine);
    }
}
