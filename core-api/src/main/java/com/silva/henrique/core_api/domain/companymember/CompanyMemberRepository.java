package com.silva.henrique.core_api.domain.companymember;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CompanyMemberRepository extends JpaRepository<CompanyMember, UUID> {

    Optional<CompanyMember> findByCompanyIdAndEmail(UUID companyId, String email);

    List<CompanyMember> findByEmailAndStatus(String email, CompanyMemberStatus status);

    Optional<CompanyMember> findByCompanyIdAndUserIdAndStatus(UUID companyId, UUID userId, CompanyMemberStatus status);

    List<CompanyMember> findByUserIdAndStatus(UUID userId, CompanyMemberStatus status);
}
