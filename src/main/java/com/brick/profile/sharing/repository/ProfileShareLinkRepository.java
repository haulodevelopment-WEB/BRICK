package com.brick.profile.sharing.repository;

import com.brick.profile.sharing.entity.ProfileShareLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProfileShareLinkRepository extends JpaRepository<ProfileShareLink, UUID> {

    @Query("SELECT l FROM ProfileShareLink l LEFT JOIN FETCH l.document LEFT JOIN FETCH l.card " +
            "WHERE l.organization.id = :orgId AND l.user.id = :userId ORDER BY l.createdAt DESC")
    List<ProfileShareLink> findDetailedByOrgAndUser(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    @Query("SELECT l FROM ProfileShareLink l JOIN FETCH l.user JOIN FETCH l.organization " +
            "LEFT JOIN FETCH l.document LEFT JOIN FETCH l.card WHERE l.shareTokenHash = :hash")
    Optional<ProfileShareLink> findDetailedByShareTokenHash(@Param("hash") String shareTokenHash);

    Optional<ProfileShareLink> findByIdAndOrganizationIdAndUserId(UUID id, UUID organizationId, UUID userId);
}
