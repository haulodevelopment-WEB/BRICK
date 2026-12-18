package com.brick.organization.repository;

import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.OrganizationMembership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationMembershipRepository extends JpaRepository<OrganizationMembership, UUID> {

    @Query("SELECT m FROM OrganizationMembership m JOIN FETCH m.organization WHERE m.user.id = :userId AND m.status = :status AND m.organization.status = com.brick.organization.entity.OrganizationStatus.ACTIVE ORDER BY m.createdAt ASC")
    List<OrganizationMembership> findActiveMembershipsByUserId(@Param("userId") UUID userId, @Param("status") MembershipStatus status);

    @Query("SELECT m FROM OrganizationMembership m JOIN FETCH m.organization WHERE m.user.id = :userId")
    List<OrganizationMembership> findAllByUserIdWithOrg(@Param("userId") UUID userId);

    @Query("SELECT m FROM OrganizationMembership m JOIN FETCH m.organization WHERE m.organization.id = :orgId AND m.user.id = :userId")
    Optional<OrganizationMembership> findByOrganizationIdAndUserId(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    @Query("SELECT m FROM OrganizationMembership m JOIN FETCH m.user WHERE m.organization.id = :orgId AND m.status = :status")
    List<OrganizationMembership> findByOrganizationIdAndStatusWithUser(@Param("orgId") UUID orgId, @Param("status") MembershipStatus status);

    long countByOrganizationIdAndStatus(UUID organizationId, MembershipStatus status);
}
