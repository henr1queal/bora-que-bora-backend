package com.silva.henrique.core_api.web.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Regra pedida pelo dono do produto: nome único não passa (previne fraude/confusão na portaria). */
class UpdateTicketHolderNameInputTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void nomeESobrenome_passa() {
        Set<ConstraintViolation<UpdateTicketHolderNameInput>> violations =
                validator.validate(new UpdateTicketHolderNameInput("Ana Silva"));

        assertThat(violations).isEmpty();
    }

    @Test
    void nomeUnico_naoPassa() {
        Set<ConstraintViolation<UpdateTicketHolderNameInput>> violations =
                validator.validate(new UpdateTicketHolderNameInput("Ana"));

        assertThat(violations).isNotEmpty();
    }

    @Test
    void espacosMultiplosEntreNomes_passa() {
        Set<ConstraintViolation<UpdateTicketHolderNameInput>> violations =
                validator.validate(new UpdateTicketHolderNameInput("Ana   Silva"));

        assertThat(violations).isEmpty();
    }

    @Test
    void vazio_naoPassa() {
        Set<ConstraintViolation<UpdateTicketHolderNameInput>> violations =
                validator.validate(new UpdateTicketHolderNameInput(""));

        assertThat(violations).isNotEmpty();
    }
}
