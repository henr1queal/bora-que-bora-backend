package com.silva.henrique.core_api.validation;

import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CnpjValidatorTest {

    private final CnpjValidator validator = new CnpjValidator();
    private final ConstraintValidatorContext context = null; // não usado pela implementação

    @Test
    void nuloOuVazio_passaSemErro() {
        assertThat(validator.isValid(null, context)).isTrue();
        assertThat(validator.isValid("", context)).isTrue();
        assertThat(validator.isValid("   ", context)).isTrue();
    }

    @Test
    void cnpjNumericoTradicionalValido_aceita() {
        assertThat(validator.isValid("11222333000181", context)).isTrue();
        assertThat(validator.isValid("11.222.333/0001-81", context)).isTrue();
    }

    @Test
    void cnpjAlfanumericoValido_aceita() {
        // dígitos verificadores calculados à mão seguindo o algoritmo (ASCII-48 + módulo-11)
        assertThat(validator.isValid("12ABC34501DE35", context)).isTrue();
        assertThat(validator.isValid("12.ABC.345/01DE-35", context)).isTrue();
        assertThat(validator.isValid("12abc34501de35", context)).isTrue(); // minúscula normaliza
    }

    @Test
    void digitoVerificadorErrado_rejeita() {
        assertThat(validator.isValid("11222333000180", context)).isFalse();
        assertThat(validator.isValid("12ABC34501DE00", context)).isFalse();
    }

    @Test
    void tamanhoErrado_rejeita() {
        assertThat(validator.isValid("1122233300018", context)).isFalse();
        assertThat(validator.isValid("112223330001811", context)).isFalse();
    }

    @Test
    void letraNosDoisUltimosDigitosVerificadores_rejeita() {
        assertThat(validator.isValid("12ABC34501DEA5", context)).isFalse();
    }
}
