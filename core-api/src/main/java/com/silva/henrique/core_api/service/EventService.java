package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.event.EventStatus;
import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.email.EmailService;
import com.silva.henrique.core_api.image.ImageProcessingService;
import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.storage.ObjectStorageClient;
import com.silva.henrique.core_api.web.dto.EventInput;
import com.silva.henrique.core_api.web.dto.EventOutput;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class EventService {

    private final EventRepository eventRepository;
    private final CompanyRepository companyRepository;
    private final HtmlSanitizerService htmlSanitizerService;
    private final EventCancellationProducer eventCancellationProducer;
    private final ImageProcessingService imageProcessingService;
    private final ObjectStorageClient objectStorageClient;
    private final TicketTypeRepository ticketTypeRepository;
    private final BatchRepository batchRepository;
    private final TicketService ticketService;
    private final EmailService emailService;

    public EventService(EventRepository eventRepository, CompanyRepository companyRepository,
                         HtmlSanitizerService htmlSanitizerService, EventCancellationProducer eventCancellationProducer,
                         ImageProcessingService imageProcessingService, ObjectStorageClient objectStorageClient,
                         TicketTypeRepository ticketTypeRepository, BatchRepository batchRepository,
                         TicketService ticketService, EmailService emailService) {
        this.eventRepository = eventRepository;
        this.companyRepository = companyRepository;
        this.htmlSanitizerService = htmlSanitizerService;
        this.eventCancellationProducer = eventCancellationProducer;
        this.imageProcessingService = imageProcessingService;
        this.objectStorageClient = objectStorageClient;
        this.ticketTypeRepository = ticketTypeRepository;
        this.batchRepository = batchRepository;
        this.ticketService = ticketService;
        this.emailService = emailService;
    }

    @Transactional
    public EventOutput create(UUID companyId, EventInput input) {
        requireCompany(companyId);
        requireFutureStartsAt(input.startsAt());
        Event event = new Event(companyId, input.name(), htmlSanitizerService.sanitize(input.description()),
                input.state(), input.city(), input.street(), input.startsAt());
        event.setAgeRating(input.ageRating());
        event.setRefundCutoffHours(input.refundCutoffHours());
        event.setHolderNameChangeEnabled(input.holderNameChangeEnabled());
        event.setHolderNameChangeCutoffHours(input.holderNameChangeCutoffHours());
        requireEndsAtAfterStartsAt(input.endsAt(), input.startsAt());
        event.setEndsAt(input.endsAt());
        eventRepository.save(event);
        return toOutput(event);
    }

    /**
     * Sem companyId: catálogo público global (só PUBLISHED).
     * Com companyId: eventos daquela empresa — todos os status se o chamador for o dono, senão só PUBLISHED.
     * state e query (busca por nome) são opcionais e se combinam via AND com o que já foi decidido acima.
     */
    public Page<EventOutput> list(UUID companyId, UUID currentUserCompanyId, BrazilianState state, String query,
                                   Pageable pageable) {
        boolean isOwner = companyId != null && companyId.equals(currentUserCompanyId);
        String status = isOwner ? null : EventStatus.PUBLISHED.name();
        String stateParam = state == null ? null : state.name();
        String queryParam = toPrefixTsQuery(query);

        return eventRepository.search(companyId, status, stateParam, queryParam, pageable).map(this::toOutput);
    }

    /**
     * websearch_to_tsquery só casa palavra inteira (com stemming) — ruim pra busca "digitando aos poucos"
     * (ex.: "forr" não acha "Forró"). Monta manualmente uma tsquery com prefixo (:*) por palavra, que casa
     * qualquer termo que comece com o que foi digitado. Cada palavra é sanitizada (só letras/números)
     * antes de virar prefixo — não é o usuário quem monta a sintaxe de tsquery, é este método.
     */
    private static String toPrefixTsQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }
        String tsQuery = Arrays.stream(rawQuery.trim().split("\\s+"))
                .map(word -> word.replaceAll("[^\\p{L}\\p{N}]", ""))
                .filter(word -> !word.isBlank())
                .map(word -> word + ":*")
                .collect(Collectors.joining(" & "));
        return tsQuery.isBlank() ? null : tsQuery;
    }

    public EventOutput getById(UUID id, UUID currentUserCompanyId) {
        Event event = findOrThrow(id);
        if (event.getStatus() != EventStatus.PUBLISHED) {
            requireOwnerOrRoot(event, currentUserCompanyId);
        }
        return toOutput(event);
    }

    @Transactional
    public EventOutput update(UUID id, UUID currentUserCompanyId, EventInput input) {
        Event event = findOrThrow(id);
        requireOwnerOrRoot(event, currentUserCompanyId);

        if (event.getStatus() != EventStatus.DRAFT && !event.getStartsAt().equals(input.startsAt())) {
            throw new ResponseStatusException(CONFLICT, "Não é possível alterar a data/hora de um evento já publicado.");
        }
        if (event.getStatus() == EventStatus.DRAFT) {
            requireFutureStartsAt(input.startsAt());
        }

        event.setName(input.name());
        event.setDescription(htmlSanitizerService.sanitize(input.description()));
        event.setState(input.state());
        event.setCity(input.city());
        event.setStreet(input.street());
        event.setStartsAt(input.startsAt());
        event.setAgeRating(input.ageRating());
        event.setRefundCutoffHours(input.refundCutoffHours());
        event.setHolderNameChangeEnabled(input.holderNameChangeEnabled());
        event.setHolderNameChangeCutoffHours(input.holderNameChangeCutoffHours());
        requireEndsAtAfterStartsAt(input.endsAt(), input.startsAt());
        event.setEndsAt(input.endsAt());
        return toOutput(event);
    }

    /** "Publicar" não deixa o evento público na hora — entra na fila de revisão do ROOT. */
    @Transactional
    public EventOutput publish(UUID id, UUID currentUserCompanyId) {
        Event event = findOrThrow(id);
        requireOwnerOrRoot(event, currentUserCompanyId);
        requirePaymentAccount(event.getCompanyId());
        requireSellableTicketType(id);
        event.submitForReview();
        return toOutput(event);
    }

    /** Fila de moderação — só ROOT. */
    public Page<EventOutput> listPendingReview(Pageable pageable) {
        CurrentUser.requireRoot();
        return eventRepository.search(null, EventStatus.PENDING_REVIEW.name(), null, null, pageable).map(this::toOutput);
    }

    /** Busca livre pra ações de emergência do ROOT (ex: achar um evento publicado pra abrir portão/encerrar venda). */
    public Page<EventOutput> searchAsAdmin(EventStatus status, String query, Pageable pageable) {
        CurrentUser.requireRoot();
        String prefixQuery = toPrefixTsQuery(query);
        String statusName = status == null ? null : status.name();
        return eventRepository.search(null, statusName, null, prefixQuery, pageable).map(this::toOutput);
    }

    @Transactional
    public EventOutput approve(UUID id) {
        CurrentUser.requireRoot();
        Event event = findOrThrow(id);
        if (event.getStatus() != EventStatus.PENDING_REVIEW) {
            throw new ResponseStatusException(CONFLICT, "Este evento não está aguardando revisão.");
        }
        event.approve();
        notifyProducer(event, contactEmail -> emailService.sendEventApproved(contactEmail, event.getName()));
        return toOutput(event);
    }

    @Transactional
    public EventOutput reject(UUID id, String reason) {
        CurrentUser.requireRoot();
        Event event = findOrThrow(id);
        if (event.getStatus() != EventStatus.PENDING_REVIEW) {
            throw new ResponseStatusException(CONFLICT, "Este evento não está aguardando revisão.");
        }
        event.reject(reason);
        notifyProducer(event, contactEmail -> emailService.sendEventRejected(contactEmail, event.getName(), reason));
        return toOutput(event);
    }

    private void notifyProducer(Event event, java.util.function.Consumer<String> notify) {
        companyRepository.findById(event.getCompanyId())
                .map(Company::getContactEmail)
                .filter(contactEmail -> contactEmail != null && !contactEmail.isBlank())
                .ifPresent(notify);
    }

    @Transactional
    public EventOutput openGates(UUID id, UUID currentUserCompanyId) {
        Event event = findOrThrow(id);
        requireOwnerOrRoot(event, currentUserCompanyId);
        if (event.getEndedAt() != null) {
            throw new ResponseStatusException(CONFLICT, "Evento encerrado — não é possível reabrir o portão.");
        }
        event.openGates();
        return toOutput(event);
    }

    @Transactional
    public EventOutput closeGates(UUID id, UUID currentUserCompanyId) {
        Event event = findOrThrow(id);
        requireOwnerOrRoot(event, currentUserCompanyId);
        event.closeGates();
        return toOutput(event);
    }

    /** Manual, acionado pela produtora dona ou ROOT — mesmo padrão de closeGates/closeSales. Idempotente. */
    @Transactional
    public EventOutput end(UUID id, UUID currentUserCompanyId) {
        Event event = findOrThrow(id);
        requireOwnerOrRoot(event, currentUserCompanyId);
        if (event.getEndedAt() == null) {
            event.end();
        }
        return toOutput(event);
    }

    /** Sem checagem de dono — acionado só pelo EventScheduler a partir de endsAt configurado pela própria produtora. */
    @Transactional
    public void endAutomatically(UUID eventId) {
        eventRepository.findById(eventId).ifPresent(event -> {
            if (event.getEndedAt() == null) {
                event.end();
            }
        });
    }

    public List<Event> findEndableEvents(Instant now) {
        return eventRepository.findByEndsAtBeforeAndEndedAtIsNull(now);
    }

    /**
     * Cancelar estorna em massa todo pedido PAID/PENDING do evento — perigoso demais pra liberar
     * sem guarda depois que o evento já está de fato acontecendo (portão aberto, gente entrando).
     * As checagens abaixo cobrem isso: evento que já começou usa "Encerrar evento", não cancelar.
     */
    @Transactional
    public EventOutput cancel(UUID id, UUID currentUserCompanyId) {
        Event event = findOrThrow(id);
        requireOwnerOrRoot(event, currentUserCompanyId);
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ResponseStatusException(CONFLICT, "Evento já está cancelado.");
        }
        if (event.getEndedAt() != null) {
            throw new ResponseStatusException(CONFLICT, "Evento já encerrado — não é possível cancelar.");
        }
        if (Instant.now().isAfter(event.getStartsAt())) {
            throw new ResponseStatusException(CONFLICT,
                    "Não é possível cancelar um evento que já começou — use \"Encerrar evento\" se ele não vai continuar.");
        }
        if (ticketService.hasUsedTicketForEvent(event.getId())) {
            throw new ResponseStatusException(CONFLICT,
                    "Não é possível cancelar: já existem ingressos validados na portaria para este evento.");
        }
        event.cancel();
        ticketService.cancelForEvent(event.getId());
        eventCancellationProducer.publish(event.getId());
        return toOutput(event);
    }

    /** Cosmético, como a descrição — pode trocar a imagem a qualquer momento, publicado ou não. */
    @Transactional
    public EventOutput uploadImage(UUID id, UUID currentUserCompanyId, MultipartFile file) {
        Event event = findOrThrow(id);
        requireOwnerOrRoot(event, currentUserCompanyId);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(BAD_REQUEST, "Falha ao ler o arquivo enviado.");
        }

        ImageProcessingService.ProcessedImage processed = imageProcessingService.process(bytes);
        String fullUrl = objectStorageClient.uploadPublic("events/" + id + "/full.webp", processed.full(), "image/webp");
        String thumbnailUrl = objectStorageClient.uploadPublic("events/" + id + "/thumbnail.webp", processed.thumbnail(), "image/webp");

        event.linkImages(fullUrl, thumbnailUrl);
        return toOutput(event);
    }

    public Event findOrThrow(UUID id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
    }

    /** Dono do evento OU ROOT (gestão administrativa/emergência) — nunca terceiro qualquer. */
    public void requireOwnerOrRoot(Event event, UUID currentUserCompanyId) {
        boolean isOwner = currentUserCompanyId != null && event.getCompanyId().equals(currentUserCompanyId);
        if (!isOwner && !CurrentUser.isRoot()) {
            throw new AccessDeniedException("Você não é o dono deste evento.");
        }
    }

    /** Tipos de ingresso e lotes só podem ser criados/editados enquanto o evento ainda não foi publicado. */
    public void requireDraft(Event event) {
        if (event.getStatus() != EventStatus.DRAFT) {
            throw new ResponseStatusException(CONFLICT, "Só é possível alterar isso enquanto o evento estiver em rascunho.");
        }
    }

    private void requireCompany(UUID companyId) {
        if (companyId == null) {
            throw new ResponseStatusException(NOT_FOUND, "Crie uma empresa antes de criar um evento.");
        }
    }

    private void requireFutureStartsAt(Instant startsAt) {
        if (!startsAt.isAfter(Instant.now())) {
            throw new ResponseStatusException(BAD_REQUEST, "A data/hora do evento precisa ser no futuro.");
        }
    }

    private void requireEndsAtAfterStartsAt(Instant endsAt, Instant startsAt) {
        if (endsAt != null && !endsAt.isAfter(startsAt)) {
            throw new ResponseStatusException(BAD_REQUEST, "O encerramento automático precisa ser depois do início do evento.");
        }
    }

    /** Só publica o evento se ele tiver pelo menos um tipo de ingresso com pelo menos um lote. */
    private void requireSellableTicketType(UUID eventId) {
        boolean hasSellable = ticketTypeRepository.findByEventIdOrderByDisplayOrderAsc(eventId).stream()
                .map(TicketType::getId)
                .anyMatch(batchRepository::existsByTicketTypeId);
        if (!hasSellable) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Adicione ao menos um tipo de ingresso com um lote antes de publicar o evento.");
        }
    }

    private void requirePaymentAccount(UUID companyId) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Empresa não encontrada."));
        if (company.getAsaasWalletId() == null) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Vincule uma conta de pagamento (walletId) antes de publicar um evento.");
        }
        if (company.getWalletVerifiedAt() == null) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Confirme que sua conta de pagamento recebe de verdade (pagamento de teste) antes de "
                            + "publicar um evento — veja \"Testar recebimento\" na Área da produtora.");
        }
    }

    private EventOutput toOutput(Event event) {
        return new EventOutput(event.getId(), event.getCompanyId(), event.getName(), event.getDescription(),
                event.getState(), event.getCity(), event.getStreet(), event.getImageUrl(), event.getImageThumbnailUrl(),
                event.getStartsAt(), event.getStatus(), event.getRejectionReason(), event.isGatesOpen(),
                event.getAgeRating(), event.getRefundCutoffHours(), event.isHolderNameChangeEnabled(),
                event.getHolderNameChangeCutoffHours(), event.getEndsAt(), event.getEndedAt());
    }
}
