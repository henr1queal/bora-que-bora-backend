package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record CompanyMemberInput(@NotBlank @Email String email) {
}
