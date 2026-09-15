package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpdateTicketHolderNameInput(
        @NotBlank
        @Pattern(regexp = "^\\S+(\\s+\\S+)+$", message = "Informe nome e sobrenome.")
        String holderName) {
}
