package com.silva.henrique.core_api.domain.company;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CompanyRepository extends JpaRepository<Company, UUID> {

    Optional<Company> findByOwnerUserId(UUID ownerUserId);

    Optional<Company> findByDocument(String document);
}
