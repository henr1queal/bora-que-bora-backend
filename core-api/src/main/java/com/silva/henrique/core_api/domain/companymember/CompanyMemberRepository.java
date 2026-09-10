package com.silva.henrique.core_api.domain.companymember;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CompanyMemberRepository extends JpaRepository<CompanyMember, UUID> {

    List<CompanyMember> findByCompanyIdOrderByCreatedAtAsc(UUID companyId);

    Optional<CompanyMember> findByCompanyIdAndEmail(UUID companyId, String email);

    List<CompanyMember> findByEmailAndStatus(String email, CompanyMemberStatus status);

    boolean existsByCompanyIdAndUserIdAndStatus(UUID companyId, UUID userId, CompanyMemberStatus status);
}
