package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;

import java.util.UUID;

public record EventStaffOutput(
        UUID id,
        UUID eventId,
        String email,
        CompanyMemberStatus memberStatus) {
}
