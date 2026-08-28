package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventStatus;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeStatus;
import com.silva.henrique.core_api.web.dto.TicketTypeInput;
import com.silva.henrique.core_api.web.dto.TicketTypeOutput;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class TicketTypeService {

    private final TicketTypeRepository ticketTypeRepository;
    private final EventService eventService;

    public TicketTypeService(TicketTypeRepository ticketTypeRepository, EventService eventService) {
        this.ticketTypeRepository = ticketTypeRepository;
        this.eventService = eventService;
    }

    @Transactional
    public TicketTypeOutput create(UUID eventId, UUID currentUserCompanyId, TicketTypeInput input) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwner(event, currentUserCompanyId);
        eventService.requireDraft(event);

        TicketType ticketType = new TicketType(eventId, input.name(), input.displayOrder());
        ticketTypeRepository.save(ticketType);
        return toOutput(ticketType);
    }

    public List<TicketTypeOutput> listByEvent(UUID eventId, UUID currentUserCompanyId) {
        Event event = eventService.findOrThrow(eventId);
        boolean isOwner = currentUserCompanyId != null && event.getCompanyId().equals(currentUserCompanyId);

        return ticketTypeRepository.findByEventIdOrderByDisplayOrderAsc(eventId).stream()
                .filter(tt -> isOwner || (event.getStatus() == EventStatus.PUBLISHED && tt.getStatus() == TicketTypeStatus.PUBLISHED))
                .map(this::toOutput)
                .toList();
    }

    @Transactional
    public TicketTypeOutput update(UUID id, UUID currentUserCompanyId, TicketTypeInput input) {
        TicketType ticketType = findOrThrow(id);
        Event event = requireOwner(ticketType, currentUserCompanyId);
        eventService.requireDraft(event);

        ticketType.setName(input.name());
        ticketType.setDisplayOrder(input.displayOrder());
        return toOutput(ticketType);
    }

    @Transactional
    public TicketTypeOutput publish(UUID id, UUID currentUserCompanyId) {
        TicketType ticketType = findOrThrow(id);
        Event event = requireOwner(ticketType, currentUserCompanyId);
        eventService.requireDraft(event);
        ticketType.publish();
        return toOutput(ticketType);
    }

    public TicketType findOrThrow(UUID id) {
        return ticketTypeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Tipo de ingresso não encontrado."));
    }

    /** Retorna o evento dono pra quem precisar checar mais alguma coisa nele (ex.: status de rascunho). */
    public Event requireOwner(TicketType ticketType, UUID currentUserCompanyId) {
        Event event = eventService.findOrThrow(ticketType.getEventId());
        eventService.requireOwner(event, currentUserCompanyId);
        return event;
    }

    private TicketTypeOutput toOutput(TicketType ticketType) {
        return new TicketTypeOutput(ticketType.getId(), ticketType.getEventId(), ticketType.getName(),
                ticketType.getDisplayOrder(), ticketType.getStatus());
    }
}
