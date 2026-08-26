package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.NotBlank;

public record CompanyInput(
        @NotBlank String name,
        String document,
        String contactEmail,
        String contactPhone) {
}
