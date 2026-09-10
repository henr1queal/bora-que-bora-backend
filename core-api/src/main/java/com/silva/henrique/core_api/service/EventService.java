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
import com.silva.henrique.core_api.image.ImageProcessingService;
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
import java.util.Arrays;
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

    public EventService(EventRepository eventRepository, CompanyRepository companyRepository,
                         HtmlSanitizerService htmlSanitizerService, EventCancellationProducer eventCancellationProducer,
                         ImageProcessingService imageProcessingService, ObjectStorageClient objectStorageClient,
                         TicketTypeRepository ticketTypeRepository, BatchRepository batchRepository,
                         TicketService ticketService) {
        this.eventRepository = eventRepository;
        this.companyRepository = companyRepository;
        this.htmlSanitizerService = htmlSanitizerService;
        this.eventCancellationProducer = eventCancellationProducer;
        this.imageProcessingService = imageProcessingService;
        this.objectStorageClient = objectStorageClient;
        this.ticketTypeRepository = ticketTypeRepository;
        this.batchRepository = batchRepository;
        this.ticketService = ticketService;
    }

    @Transactional
    public EventOutput create(UUID companyId, EventInput input) {
        requireCompany(companyId);
        Event event = new Event(companyId, input.name(), htmlSanitizerService.sanitize(input.description()),
                input.state(), input.city(), input.street(), input.startsAt());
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
            requireOwner(event, currentUserCompanyId);
        }
        return toOutput(event);
    }

    @Transactional
    public EventOutput update(UUID id, UUID currentUserCompanyId, EventInput input) {
        Event event = findOrThrow(id);
        requireOwner(event, currentUserCompanyId);

        if (event.getStatus() != EventStatus.DRAFT && !event.getStartsAt().equals(input.startsAt())) {
            throw new ResponseStatusException(CONFLICT, "Não é possível alterar a data/hora de um evento já publicado.");
        }

        event.setName(input.name());
        event.setDescription(htmlSanitizerService.sanitize(input.description()));
        event.setState(input.state());
        event.setCity(input.city());
        event.setStreet(input.street());
        event.setStartsAt(input.startsAt());
        return toOutput(event);
    }

    @Transactional
    public EventOutput publish(UUID id, UUID currentUserCompanyId) {
        Event event = findOrThrow(id);
        requireOwner(event, currentUserCompanyId);
        requirePaymentAccount(currentUserCompanyId);
        requireSellableTicketType(id);
        event.publish();
        return toOutput(event);
    }

    @Transactional
    public EventOutput cancel(UUID id, UUID currentUserCompanyId) {
        Event event = findOrThrow(id);
        requireOwner(event, currentUserCompanyId);
        event.cancel();
        ticketService.cancelForEvent(event.getId());
        eventCancellationProducer.publish(event.getId());
        return toOutput(event);
    }

    /** Cosmético, como a descrição — pode trocar a imagem a qualquer momento, publicado ou não. */
    @Transactional
    public EventOutput uploadImage(UUID id, UUID currentUserCompanyId, MultipartFile file) {
        Event event = findOrThrow(id);
        requireOwner(event, currentUserCompanyId);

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

    public void requireOwner(Event event, UUID currentUserCompanyId) {
        if (currentUserCompanyId == null || !event.getCompanyId().equals(currentUserCompanyId)) {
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
    }

    private EventOutput toOutput(Event event) {
        return new EventOutput(event.getId(), event.getCompanyId(), event.getName(), event.getDescription(),
                event.getState(), event.getCity(), event.getStreet(), event.getImageUrl(), event.getImageThumbnailUrl(),
                event.getStartsAt(), event.getStatus());
    }
}
