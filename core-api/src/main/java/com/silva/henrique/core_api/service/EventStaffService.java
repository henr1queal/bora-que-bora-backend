package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMember;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.eventstaff.EventStaff;
import com.silva.henrique.core_api.domain.eventstaff.EventStaffRepository;
import com.silva.henrique.core_api.email.EmailService;
import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.web.dto.EventStaffInput;
import com.silva.henrique.core_api.web.dto.EventStaffOutput;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Quem valida ingresso de qual evento — escopado por evento, não pela empresa inteira (um
 * CompanyMember só autoriza check-in dos eventos em que tem um EventStaff associado).
 *
 * Não depende de EventService de propósito: EventService já depende de TicketService (pra cancelar
 * ingresso quando o evento é cancelado), e TicketService precisa consultar EventStaffRepository na
 * autorização do check-in — dependência circular se este serviço também passasse por EventService.
 * Mesmo padrão que TicketService.requireOwnerOrStaff já usa hoje (acesso direto a Event/Company).
 */
@Service
public class EventStaffService {

    private final EventStaffRepository eventStaffRepository;
    private final CompanyMemberService companyMemberService;
    private final EventRepository eventRepository;
    private final CompanyRepository companyRepository;
    private final EmailService emailService;

    public EventStaffService(EventStaffRepository eventStaffRepository, CompanyMemberService companyMemberService,
                              EventRepository eventRepository, CompanyRepository companyRepository,
                              EmailService emailService) {
        this.eventStaffRepository = eventStaffRepository;
        this.companyMemberService = companyMemberService;
        this.eventRepository = eventRepository;
        this.companyRepository = companyRepository;
        this.emailService = emailService;
    }

    @Transactional
    public EventStaffOutput assign(UUID eventId, UUID currentUserId, EventStaffInput input) {
        Event event = findEventOrThrow(eventId);
        requireOwner(event, currentUserId);

        CompanyMember member = companyMemberService.findOrCreateForInvite(event.getCompanyId(), input.email());

        if (eventStaffRepository.existsByEventIdAndCompanyMemberId(eventId, member.getId())) {
            throw new ResponseStatusException(CONFLICT, "Essa pessoa já valida ingressos deste evento.");
        }

        EventStaff assignment = new EventStaff(eventId, member.getId());
        eventStaffRepository.save(assignment);

        if (member.getStatus() == CompanyMemberStatus.ACTIVE) {
            emailService.sendEventStaffAssigned(member.getEmail(), event.getName());
        } else {
            emailService.sendEventStaffInvited(member.getEmail(), event.getName());
        }

        return toOutput(assignment, member);
    }

    public List<EventStaffOutput> list(UUID eventId, UUID currentUserId) {
        Event event = findEventOrThrow(eventId);
        requireOwner(event, currentUserId);

        return eventStaffRepository.findByEventIdOrderByCreatedAtAsc(eventId).stream()
                .map(assignment -> toOutput(assignment, companyMemberService.findByIdOrThrow(assignment.getCompanyMemberId())))
                .toList();
    }

    @Transactional
    public void remove(UUID eventId, UUID assignmentId, UUID currentUserId) {
        Event event = findEventOrThrow(eventId);
        requireOwner(event, currentUserId);

        EventStaff assignment = eventStaffRepository.findById(assignmentId)
                .filter(a -> a.getEventId().equals(eventId))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Atribuição não encontrada."));
        eventStaffRepository.delete(assignment);
    }

    private Event findEventOrThrow(UUID id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Evento não encontrado."));
    }

    private void requireOwner(Event event, UUID currentUserId) {
        boolean isOwner = companyRepository.findById(event.getCompanyId()).map(c -> c.isOwnedBy(currentUserId)).orElse(false);
        if (!isOwner && !CurrentUser.isRoot()) {
            throw new AccessDeniedException("Você não é o dono deste evento.");
        }
    }

    private EventStaffOutput toOutput(EventStaff assignment, CompanyMember member) {
        return new EventStaffOutput(assignment.getId(), assignment.getEventId(), member.getEmail(), member.getStatus());
    }
}
