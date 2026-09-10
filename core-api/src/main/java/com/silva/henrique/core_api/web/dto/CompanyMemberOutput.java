package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.companymember.CompanyMemberRole;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;

import java.util.UUID;

public record CompanyMemberOutput(
        UUID id,
        UUID companyId,
        String email,
        CompanyMemberRole role,
        CompanyMemberStatus status) {
}
