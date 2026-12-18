package com.brick.profile.sharing.repository;

import com.brick.profile.sharing.entity.ProfileShareRecipient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProfileShareRecipientRepository extends JpaRepository<ProfileShareRecipient, UUID> {
    List<ProfileShareRecipient> findByShareLinkIdOrderByCreatedAtAsc(UUID shareLinkId);
    boolean existsByShareLinkIdAndRecipientEmailIgnoreCase(UUID shareLinkId, String recipientEmail);
}
