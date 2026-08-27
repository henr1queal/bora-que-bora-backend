package com.silva.henrique.tickets_api.records;

import jakarta.validation.constraints.NotBlank;

public record CheckoutRequestDTO(
        @NotBlank(message = "reservationId cannot be empty.") String reservationId,
        @NotBlank(message = "userId cannot be empty.") String userId,
        @NotBlank(message = "buyerName cannot be empty.") String buyerName,
        @NotBlank(message = "buyerEmail cannot be empty.") String buyerEmail,
        @NotBlank(message = "buyerCpfCnpj cannot be empty.") String buyerCpfCnpj,
        @NotBlank(message = "buyerPhone cannot be empty.") String buyerPhone,
        @NotBlank(message = "buyerAddress cannot be empty.") String buyerAddress,
        @NotBlank(message = "buyerAddressNumber cannot be empty.") String buyerAddressNumber,
        @NotBlank(message = "buyerPostalCode cannot be empty.") String buyerPostalCode,
        @NotBlank(message = "buyerProvince cannot be empty.") String buyerProvince) {
}
