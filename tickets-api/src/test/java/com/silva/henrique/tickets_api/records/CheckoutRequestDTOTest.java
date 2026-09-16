package com.silva.henrique.tickets_api.records;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Regra pedida pelo dono do produto: nome único não passa (previne fraude/confusão na portaria). */
class CheckoutRequestDTOTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private CheckoutRequestDTO withHolderNames(List<String> holderNames) {
        return new CheckoutRequestDTO("res-1", "Comprador Teste", "comprador@teste.com", "11144477735",
                "82999999999", "Rua X", "100", "57000000", "Centro", holderNames, null, null);
    }

    @Test
    void nomesComPeloMenosDuasPalavrasCadaUm_passa() {
        Set<ConstraintViolation<CheckoutRequestDTO>> violations =
                validator.validate(withHolderNames(List.of("Ana Silva", "João  Souza")));

        assertThat(violations).isEmpty();
    }

    @Test
    void nomeUnicoEmQualquerPosicaoDaLista_naoPassa() {
        Set<ConstraintViolation<CheckoutRequestDTO>> violations =
                validator.validate(withHolderNames(List.of("Ana Silva", "Joao")));

        assertThat(violations).isNotEmpty();
    }
}
