package com.silva.henrique.core_api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Algoritmo oficial da Receita Federal pro novo CNPJ alfanumérico: cada caractere (dígito ou letra
 * maiúscula) vira um valor numérico via (código ASCII do caractere - 48) — '0'-'9' já dá 0-9
 * direto, 'A'-'Z' dá 17-42 — e os dígitos verificadores continuam sendo calculados pelo mesmo
 * módulo-11 de sempre. Reduz exatamente ao algoritmo tradicional quando todos os caracteres são
 * dígitos, então também valida CNPJ no formato antigo sem nenhum caso especial.
 */
public class CnpjValidator implements ConstraintValidator<ValidCnpj, String> {

    private static final int[] FIRST_WEIGHTS = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] SECOND_WEIGHTS = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }

        String normalized = value.replaceAll("[.\\-/\\s]", "").toUpperCase();
        if (normalized.length() != 14) {
            return false;
        }
        for (int i = 0; i < 12; i++) {
            char c = normalized.charAt(i);
            boolean isDigit = c >= '0' && c <= '9';
            boolean isUpperLetter = c >= 'A' && c <= 'Z';
            if (!isDigit && !isUpperLetter) {
                return false;
            }
        }
        if (!Character.isDigit(normalized.charAt(12)) || !Character.isDigit(normalized.charAt(13))) {
            return false;
        }

        int[] values = new int[14];
        for (int i = 0; i < 14; i++) {
            values[i] = normalized.charAt(i) - '0';
        }

        int firstCheckDigit = checkDigit(values, 12, FIRST_WEIGHTS);
        if (firstCheckDigit != values[12]) {
            return false;
        }
        int secondCheckDigit = checkDigit(values, 13, SECOND_WEIGHTS);
        return secondCheckDigit == values[13];
    }

    private static int checkDigit(int[] values, int length, int[] weights) {
        int sum = 0;
        for (int i = 0; i < length; i++) {
            sum += values[i] * weights[i];
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }
}
