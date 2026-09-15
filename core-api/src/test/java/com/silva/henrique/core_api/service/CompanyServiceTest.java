package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.web.dto.CompanyInput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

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

    private CompanyService companyService;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        companyService = new CompanyService(companyRepository);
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
}
