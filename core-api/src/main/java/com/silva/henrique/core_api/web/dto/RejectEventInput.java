package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.NotBlank;

public record RejectEventInput(@NotBlank(message = "Informe o motivo da rejeição.") String reason) {
}
