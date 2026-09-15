package com.silva.henrique.core_api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Aceita o formato tradicional (14 dígitos) e o novo formato alfanumérico da Receita Federal
 * (12 caracteres alfanuméricos + 2 dígitos verificadores, sempre numéricos). Nulo/vazio passa —
 * use junto com @NotBlank quando o campo for obrigatório.
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = CnpjValidator.class)
public @interface ValidCnpj {

    String message() default "CNPJ inválido.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
