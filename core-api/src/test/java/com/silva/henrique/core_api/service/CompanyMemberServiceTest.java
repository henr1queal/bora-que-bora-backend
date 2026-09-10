package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.companymember.CompanyMember;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.web.dto.CompanyMemberInput;
import com.silva.henrique.core_api.web.dto.CompanyMemberOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompanyMemberServiceTest {

    @Mock
    private CompanyMemberRepository companyMemberRepository;

    @Mock
    private CompanyService companyService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CompanyMemberService companyMemberService;

    private Company companyOwnedBy(UUID ownerUserId) {
        return new Company(ownerUserId, "Produtora Teste", null, "contato@teste.com", "82999999999");
    }

    @Test
    void invite_emailJaTemConta_ativaNaHora() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        UUID invitedUserId = UUID.randomUUID();
        Company company = companyOwnedBy(ownerId);
        ReflectionTestUtils.setField(company, "id", companyId);

        User existingUser = new User("Fulano", "fulano@teste.com", "hash");
        ReflectionTestUtils.setField(existingUser, "id", invitedUserId);

        when(companyService.findOrThrow(companyId)).thenReturn(company);
        when(companyMemberRepository.findByCompanyIdAndEmail(companyId, "fulano@teste.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("fulano@teste.com")).thenReturn(Optional.of(existingUser));

        CompanyMemberOutput output = companyMemberService.invite(companyId, ownerId, new CompanyMemberInput("fulano@teste.com"));

        assertThat(output.status()).isEqualTo(CompanyMemberStatus.ACTIVE);
        verify(companyService).requireOwner(company, ownerId);
        verify(companyMemberRepository).save(any(CompanyMember.class));
    }

    @Test
    void invite_emailSemConta_ficaPendente() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Company company = companyOwnedBy(ownerId);
        ReflectionTestUtils.setField(company, "id", companyId);

        when(companyService.findOrThrow(companyId)).thenReturn(company);
        when(companyMemberRepository.findByCompanyIdAndEmail(companyId, "novo@teste.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("novo@teste.com")).thenReturn(Optional.empty());

        CompanyMemberOutput output = companyMemberService.invite(companyId, ownerId, new CompanyMemberInput("novo@teste.com"));

        assertThat(output.status()).isEqualTo(CompanyMemberStatus.PENDING);
    }

    @Test
    void invite_emailJaConvidadoNaMesmaEmpresa_conflita() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Company company = companyOwnedBy(ownerId);
        ReflectionTestUtils.setField(company, "id", companyId);

        when(companyService.findOrThrow(companyId)).thenReturn(company);
        when(companyMemberRepository.findByCompanyIdAndEmail(companyId, "ja@teste.com"))
                .thenReturn(Optional.of(new CompanyMember(companyId, "ja@teste.com")));

        assertThatThrownBy(() -> companyMemberService.invite(companyId, ownerId, new CompanyMemberInput("ja@teste.com")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void invite_naoDono_negaAcesso() {
        UUID ownerId = UUID.randomUUID();
        UUID outroUserId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Company company = companyOwnedBy(ownerId);
        ReflectionTestUtils.setField(company, "id", companyId);

        when(companyService.findOrThrow(companyId)).thenReturn(company);
        doThrowOnRequireOwner(company, outroUserId);

        assertThatThrownBy(() -> companyMemberService.invite(companyId, outroUserId, new CompanyMemberInput("x@teste.com")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void activatePendingInvites_ativaTodosOsConvitesPendentesDaqueleEmail() {
        UUID userId = UUID.randomUUID();
        CompanyMember pending1 = new CompanyMember(UUID.randomUUID(), "novo@teste.com");
        CompanyMember pending2 = new CompanyMember(UUID.randomUUID(), "novo@teste.com");
        when(companyMemberRepository.findByEmailAndStatus("novo@teste.com", CompanyMemberStatus.PENDING))
                .thenReturn(java.util.List.of(pending1, pending2));

        companyMemberService.activatePendingInvites("novo@teste.com", userId);

        assertThat(pending1.getStatus()).isEqualTo(CompanyMemberStatus.ACTIVE);
        assertThat(pending1.getUserId()).isEqualTo(userId);
        assertThat(pending2.getStatus()).isEqualTo(CompanyMemberStatus.ACTIVE);
    }

    private void doThrowOnRequireOwner(Company company, UUID currentUserId) {
        org.mockito.Mockito.doThrow(new AccessDeniedException("Você não é o dono desta empresa."))
                .when(companyService).requireOwner(company, currentUserId);
    }
}
