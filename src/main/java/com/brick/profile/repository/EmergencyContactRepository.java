package com.brick.profile.repository;

import com.brick.profile.entity.EmergencyContact;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EmergencyContactRepository extends JpaRepository<EmergencyContact, UUID> {
    Optional<EmergencyContact> findByUserId(UUID userId);
    void deleteByUserId(UUID userId);
}
