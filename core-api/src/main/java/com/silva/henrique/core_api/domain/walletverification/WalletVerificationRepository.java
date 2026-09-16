package com.silva.henrique.core_api.domain.walletverification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WalletVerificationRepository extends JpaRepository<WalletVerification, UUID> {

    Optional<WalletVerification> findFirstByCompanyIdOrderByCreatedAtDesc(UUID companyId);
}
