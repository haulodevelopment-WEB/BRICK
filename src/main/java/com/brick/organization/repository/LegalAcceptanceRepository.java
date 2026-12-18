package com.brick.organization.repository;

import com.brick.organization.entity.LegalAcceptance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LegalAcceptanceRepository extends JpaRepository<LegalAcceptance, UUID> {
    List<LegalAcceptance> findByOrganizationId(UUID organizationId);
    List<LegalAcceptance> findByUserId(UUID userId);
}
