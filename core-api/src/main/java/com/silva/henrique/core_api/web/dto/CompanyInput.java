package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CompanyInput(
        @NotBlank String name,
        String document,
        String contactEmail,
        String contactPhone,
        @Size(max = 1000) String about) {
}
