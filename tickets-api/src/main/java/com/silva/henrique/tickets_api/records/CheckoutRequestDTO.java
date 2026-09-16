package com.silva.henrique.tickets_api.records;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

import java.util.List;

public record CheckoutRequestDTO(
        @NotBlank(message = "reservationId cannot be empty.") String reservationId,
        @NotBlank(message = "buyerName cannot be empty.")
        @Pattern(regexp = "^\\S+(\\s+\\S+)+$", message = "Informe nome e sobrenome do comprador.")
        String buyerName,
        @NotBlank(message = "buyerEmail cannot be empty.") String buyerEmail,
        @NotBlank(message = "buyerCpfCnpj cannot be empty.") String buyerCpfCnpj,
        @NotBlank(message = "buyerPhone cannot be empty.") String buyerPhone,
        @NotBlank(message = "buyerAddress cannot be empty.") String buyerAddress,
        @NotBlank(message = "buyerAddressNumber cannot be empty.") String buyerAddressNumber,
        @NotBlank(message = "buyerPostalCode cannot be empty.") String buyerPostalCode,
        @NotBlank(message = "buyerProvince cannot be empty.") String buyerProvince,
        @NotEmpty(message = "holderNames cannot be empty.")
        List<
            @NotBlank(message = "holderNames cannot contain blank names.")
            @Pattern(regexp = "^\\S+(\\s+\\S+)+$", message = "Informe nome e sobrenome para cada titular.")
            String
        > holderNames,
        String couponCode,
        String referrerCode) {
}
