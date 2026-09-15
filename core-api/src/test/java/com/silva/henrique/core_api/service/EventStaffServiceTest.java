package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMember;
import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.eventstaff.EventStaff;
import com.silva.henrique.core_api.domain.eventstaff.EventStaffRepository;
import com.silva.henrique.core_api.domain.user.UserRole;
import com.silva.henrique.core_api.email.EmailService;
import com.silva.henrique.core_api.security.AuthenticatedPrincipal;
import com.silva.henrique.core_api.web.dto.EventStaffInput;
import com.silva.henrique.core_api.web.dto.EventStaffOutput;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventStaffServiceTest {

    @Mock
    private EventStaffRepository eventStaffRepository;
    @Mock
    private CompanyMemberService companyMemberService;
    @Mock
    private EventRepository eventRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private EmailService emailService;

    @InjectMocks
    private EventStaffService eventStaffService;

    private void loginAs(UserRole role) {
        var principal = new AuthenticatedPrincipal(UUID.randomUUID(), null, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, java.util.List.of()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private Event eventOf(UUID companyId) {
        Event event = new Event(companyId, "Show Teste", "<p>x</p>", BrazilianState.AL, "Maceió", "Rua X",
                Instant.now().plus(30, java.time.temporal.ChronoUnit.DAYS));
        ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
        return event;
    }

    @Test
    void assign_membroJaTemConta_criaAtribuicaoEMandaEmailDeAtribuido() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        CompanyMember member = new CompanyMember(companyId, "staff@teste.com");
        ReflectionTestUtils.setField(member, "id", UUID.randomUUID());
        member.activate(UUID.randomUUID());

        when(eventRepository.findById(event.getId())).thenReturn(java.util.Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(java.util.Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(companyMemberService.findOrCreateForInvite(companyId, "staff@teste.com")).thenReturn(member);
        when(eventStaffRepository.existsByEventIdAndCompanyMemberId(event.getId(), member.getId())).thenReturn(false);

        EventStaffOutput output = eventStaffService.assign(event.getId(), ownerId, new EventStaffInput("staff@teste.com"));

        assertThat(output.email()).isEqualTo("staff@teste.com");
        verify(eventStaffRepository).save(any(EventStaff.class));
        verify(emailService).sendEventStaffAssigned("staff@teste.com", "Show Teste");
        verify(emailService, never()).sendEventStaffInvited(any(), any());
    }

    @Test
    void assign_membroSemConta_criaAtribuicaoEMandaEmailDeConvite() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        CompanyMember member = new CompanyMember(companyId, "novo@teste.com");
        ReflectionTestUtils.setField(member, "id", UUID.randomUUID());

        when(eventRepository.findById(event.getId())).thenReturn(java.util.Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(java.util.Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(companyMemberService.findOrCreateForInvite(companyId, "novo@teste.com")).thenReturn(member);
        when(eventStaffRepository.existsByEventIdAndCompanyMemberId(event.getId(), member.getId())).thenReturn(false);

        eventStaffService.assign(event.getId(), ownerId, new EventStaffInput("novo@teste.com"));

        verify(emailService).sendEventStaffInvited("novo@teste.com", "Show Teste");
        verify(emailService, never()).sendEventStaffAssigned(any(), any());
    }

    @Test
    void assign_jaAtribuidoAEsteEvento_conflita() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        CompanyMember member = new CompanyMember(companyId, "staff@teste.com");
        ReflectionTestUtils.setField(member, "id", UUID.randomUUID());

        when(eventRepository.findById(event.getId())).thenReturn(java.util.Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(java.util.Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(companyMemberService.findOrCreateForInvite(companyId, "staff@teste.com")).thenReturn(member);
        when(eventStaffRepository.existsByEventIdAndCompanyMemberId(event.getId(), member.getId())).thenReturn(true);

        assertThatThrownBy(() -> eventStaffService.assign(event.getId(), ownerId, new EventStaffInput("staff@teste.com")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void assign_naoDono_negaAcesso() {
        loginAs(UserRole.USER);
        UUID ownerId = UUID.randomUUID();
        UUID intrusoId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);

        when(eventRepository.findById(event.getId())).thenReturn(java.util.Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(java.util.Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));

        assertThatThrownBy(() -> eventStaffService.assign(event.getId(), intrusoId, new EventStaffInput("x@teste.com")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void remove_dono_removeAAtribuicao() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        EventStaff assignment = new EventStaff(event.getId(), UUID.randomUUID());
        ReflectionTestUtils.setField(assignment, "id", UUID.randomUUID());

        when(eventRepository.findById(event.getId())).thenReturn(java.util.Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(java.util.Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(eventStaffRepository.findById(assignment.getId())).thenReturn(java.util.Optional.of(assignment));

        eventStaffService.remove(event.getId(), assignment.getId(), ownerId);

        verify(eventStaffRepository).delete(assignment);
    }
}
