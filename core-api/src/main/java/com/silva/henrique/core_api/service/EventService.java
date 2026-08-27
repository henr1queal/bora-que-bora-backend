package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.event.EventStatus;
import com.silva.henrique.core_api.web.dto.EventInput;
import com.silva.henrique.core_api.web.dto.EventOutput;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class EventService {

    private final EventRepository eventRepository;
    private final CompanyRepository companyRepository;
    private final HtmlSanitizerService htmlSanitizerService;
    private final EventCancellationProducer eventCancellationProducer;

    public EventService(EventRepository eventRepository, CompanyRepository companyRepository,
                         HtmlSanitizerService htmlSanitizerService, EventCancellationProducer eventCancellationProducer) {
        this.eventRepository = eventRepository;
        this.companyRepository = companyRepository;
        this.htmlSanitizerService = htmlSanitizerService;
        this.eventCancellationProducer = eventCancellationProducer;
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
     */
    public Page<EventOutput> list(UUID companyId, UUID currentUserCompanyId, Pageable pageable) {
        if (companyId == null) {
            return eventRepository.findByStatus(EventStatus.PUBLISHED, pageable).map(this::toOutput);
        }
        boolean isOwner = companyId.equals(currentUserCompanyId);
        Page<Event> page = isOwner
                ? eventRepository.findByCompanyId(companyId, pageable)
                : eventRepository.findByCompanyIdAndStatus(companyId, EventStatus.PUBLISHED, pageable);
        return page.map(this::toOutput);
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
        event.publish();
        return toOutput(event);
    }

    @Transactional
    public EventOutput cancel(UUID id, UUID currentUserCompanyId) {
        Event event = findOrThrow(id);
        requireOwner(event, currentUserCompanyId);
        event.cancel();
        eventCancellationProducer.publish(event.getId());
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

    private void requireCompany(UUID companyId) {
        if (companyId == null) {
            throw new ResponseStatusException(NOT_FOUND, "Crie uma empresa antes de criar um evento.");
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
                event.getState(), event.getCity(), event.getStreet(), event.getStartsAt(), event.getStatus());
    }
}
