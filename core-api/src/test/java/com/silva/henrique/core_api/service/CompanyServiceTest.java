package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.walletverification.WalletVerification;
import com.silva.henrique.core_api.domain.walletverification.WalletVerificationRepository;
import com.silva.henrique.core_api.domain.walletverification.WalletVerificationStatus;
import com.silva.henrique.core_api.web.dto.CompanyInput;
import com.silva.henrique.core_api.web.dto.WalletVerificationOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompanyServiceTest {

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private WalletVerificationRepository walletVerificationRepository;

    @Mock
    private WalletVerificationRequestedProducer walletVerificationRequestedProducer;

    private CompanyService companyService;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        companyService = new CompanyService(companyRepository, walletVerificationRepository,
                walletVerificationRequestedProducer, new BigDecimal("10.00"));
    }

    @Test
    void create_documentoAlfanumericoComPontuacao_normalizaPreservandoLetras() {
        UUID ownerId = UUID.randomUUID();
        when(companyRepository.findByOwnerUserId(ownerId)).thenReturn(Optional.empty());
        when(companyRepository.findByDocument("12ABC34501DE35")).thenReturn(Optional.empty());

        companyService.create(ownerId, new CompanyInput("Produtora X", "12.ABC.345/01DE-35", "a@a.com", "1", null));

        ArgumentCaptor<Company> captor = ArgumentCaptor.forClass(Company.class);
        verify(companyRepository).save(captor.capture());
        assertThat(captor.getValue().getDocument()).isEqualTo("12ABC34501DE35");
    }

    @Test
    void create_documentoJaCadastrado_rejeitaComConflito() {
        UUID ownerId = UUID.randomUUID();
        when(companyRepository.findByOwnerUserId(ownerId)).thenReturn(Optional.empty());
        Company existing = new Company(UUID.randomUUID(), "Outra", "11222333000181", "b@b.com", "2");
        org.springframework.test.util.ReflectionTestUtils.setField(existing, "id", UUID.randomUUID());
        when(companyRepository.findByDocument("11222333000181")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> companyService.create(ownerId,
                new CompanyInput("Produtora X", "11.222.333/0001-81", "a@a.com", "1", null)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("documento");
    }

    @Test
    void update_documentoInvalidoOuNulo_naoTravaEdicaoDeEmpresaExistente() {
        UUID ownerId = UUID.randomUUID();
        Company company = new Company(ownerId, "Produtora X", null, "a@a.com", "1");
        UUID companyId = UUID.randomUUID();
        org.springframework.test.util.ReflectionTestUtils.setField(company, "id", companyId);
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

        companyService.update(companyId, ownerId, new CompanyInput("Produtora X Ltda", null, "a@a.com", "1", null));

        assertThat(company.getName()).isEqualTo("Produtora X Ltda");
        assertThat(company.getDocument()).isNull();
    }

    @Test
    void requestWalletVerification_semWalletIdVinculado_rejeitaComBadRequest() {
        UUID ownerId = UUID.randomUUID();
        Company company = new Company(ownerId, "Produtora X", null, "a@a.com", "1");
        UUID companyId = UUID.randomUUID();
        org.springframework.test.util.ReflectionTestUtils.setField(company, "id", companyId);
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

        assertThatThrownBy(() -> companyService.requestWalletVerification(companyId, ownerId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("walletId");
    }

    @Test
    void requestWalletVerification_comWalletIdVinculado_criaVerificacaoEPublicaEvento() {
        UUID ownerId = UUID.randomUUID();
        Company company = new Company(ownerId, "Produtora X", null, "a@a.com", "1");
        UUID companyId = UUID.randomUUID();
        org.springframework.test.util.ReflectionTestUtils.setField(company, "id", companyId);
        company.linkAsaasWallet("wallet-123");
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

        WalletVerificationOutput output = companyService.requestWalletVerification(companyId, ownerId);

        assertThat(output.amount()).isEqualByComparingTo("10.00");
        assertThat(output.status()).isEqualTo(WalletVerificationStatus.PENDING_CHECKOUT);
        ArgumentCaptor<WalletVerification> captor = ArgumentCaptor.forClass(WalletVerification.class);
        verify(walletVerificationRepository).save(captor.capture());
        assertThat(captor.getValue().getCompanyId()).isEqualTo(companyId);
        verify(walletVerificationRequestedProducer).publish(captor.getValue().getId());
    }

    @Test
    void getLatestWalletVerification_naoDono_lancaAccessDenied() {
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        Company company = new Company(ownerId, "Produtora X", null, "a@a.com", "1");
        UUID companyId = UUID.randomUUID();
        org.springframework.test.util.ReflectionTestUtils.setField(company, "id", companyId);
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

        assertThatThrownBy(() -> companyService.getLatestWalletVerification(companyId, otherUserId))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }
}
