package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMember;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.web.dto.MyCompanyMembershipOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompanyMemberServiceTest {

    @Mock
    private CompanyMemberRepository companyMemberRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CompanyMemberService companyMemberService;

    @Test
    void findOrCreateForInvite_membroJaExiste_retornaOMesmo() {
        UUID companyId = UUID.randomUUID();
        CompanyMember existing = new CompanyMember(companyId, "ja@teste.com");
        when(companyMemberRepository.findByCompanyIdAndEmail(companyId, "ja@teste.com")).thenReturn(Optional.of(existing));

        CompanyMember result = companyMemberService.findOrCreateForInvite(companyId, "ja@teste.com");

        assertThat(result).isSameAs(existing);
        verify(companyMemberRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void findOrCreateForInvite_emailComContaExistente_criaJaAtivo() {
        UUID companyId = UUID.randomUUID();
        User existingUser = new User("Fulano", "fulano@teste.com", "hash");
        ReflectionTestUtils.setField(existingUser, "id", UUID.randomUUID());

        when(companyMemberRepository.findByCompanyIdAndEmail(companyId, "fulano@teste.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("fulano@teste.com")).thenReturn(Optional.of(existingUser));

        CompanyMember result = companyMemberService.findOrCreateForInvite(companyId, "fulano@teste.com");

        assertThat(result.getStatus()).isEqualTo(CompanyMemberStatus.ACTIVE);
        assertThat(result.getUserId()).isEqualTo(existingUser.getId());
        verify(companyMemberRepository).save(result);
    }

    @Test
    void findOrCreateForInvite_emailSemConta_criaPendente() {
        UUID companyId = UUID.randomUUID();
        when(companyMemberRepository.findByCompanyIdAndEmail(companyId, "novo@teste.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("novo@teste.com")).thenReturn(Optional.empty());

        CompanyMember result = companyMemberService.findOrCreateForInvite(companyId, "novo@teste.com");

        assertThat(result.getStatus()).isEqualTo(CompanyMemberStatus.PENDING);
        assertThat(result.getUserId()).isNull();
    }

    @Test
    void activatePendingInvites_ativaTodosOsConvitesPendentesDaqueleEmail() {
        UUID userId = UUID.randomUUID();
        CompanyMember pending1 = new CompanyMember(UUID.randomUUID(), "novo@teste.com");
        CompanyMember pending2 = new CompanyMember(UUID.randomUUID(), "novo@teste.com");
        when(companyMemberRepository.findByEmailAndStatus("novo@teste.com", CompanyMemberStatus.PENDING))
                .thenReturn(List.of(pending1, pending2));

        companyMemberService.activatePendingInvites("novo@teste.com", userId);

        assertThat(pending1.getStatus()).isEqualTo(CompanyMemberStatus.ACTIVE);
        assertThat(pending1.getUserId()).isEqualTo(userId);
        assertThat(pending2.getStatus()).isEqualTo(CompanyMemberStatus.ACTIVE);
    }

    @Test
    void listMyMemberships_retornaAsEmpresasQueOUsuarioEEquipeAtiva() {
        UUID userId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        CompanyMember member = new CompanyMember(companyId, "eu@teste.com");
        Company company = new Company(UUID.randomUUID(), "Produtora X", null, "a@a.com", "1");

        when(companyMemberRepository.findByUserIdAndStatus(userId, CompanyMemberStatus.ACTIVE)).thenReturn(List.of(member));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

        List<MyCompanyMembershipOutput> result = companyMemberService.listMyMemberships(userId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).companyId()).isEqualTo(companyId);
        assertThat(result.get(0).companyName()).isEqualTo("Produtora X");
    }
}
