package com.brick.organization.repository;

import com.brick.organization.entity.Organization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {
    @Override
    long count();
    Optional<Organization> findByName(String name);
}
