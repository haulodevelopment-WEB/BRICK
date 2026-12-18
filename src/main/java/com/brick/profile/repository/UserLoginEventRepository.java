package com.brick.profile.repository;

import com.brick.profile.entity.UserLoginEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserLoginEventRepository extends JpaRepository<UserLoginEvent, UUID> {

    boolean existsByAuthEventKey(String authEventKey);

    interface LoginTimestampProjection {
        UUID getId();
        Instant getLoginAt();
        String getTimezoneAtLogin();
        String getAuthenticationMethod();
    }

    @Query("""
        SELECT e.id AS id,
               e.loginAt AS loginAt,
               e.timezoneAtLogin AS timezoneAtLogin,
               e.authenticationMethod AS authenticationMethod
        FROM UserLoginEvent e
        WHERE e.organization.id = :orgId
          AND e.user.id = :userId
          AND e.loginAt >= :startUtc
          AND e.loginAt < :endUtc
        ORDER BY e.loginAt ASC
    """)
    List<LoginTimestampProjection> findProjectionBetween(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc);

    @Query("""
        SELECT e FROM UserLoginEvent e
        LEFT JOIN FETCH e.session
        WHERE e.organization.id = :orgId
          AND e.user.id = :userId
          AND e.loginAt >= :startUtc
          AND e.loginAt < :endUtc
        ORDER BY e.loginAt ASC
    """)
    List<UserLoginEvent> findEventsWithSessionBetween(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc);

    Page<UserLoginEvent> findByOrganizationIdAndUserIdOrderByLoginAtDesc(
            UUID organizationId, UUID userId, Pageable pageable);

    Optional<UserLoginEvent> findFirstByOrganizationIdAndUserIdOrderByLoginAtAsc(UUID organizationId, UUID userId);

    Optional<UserLoginEvent> findFirstByOrganizationIdAndUserIdOrderByLoginAtDesc(UUID organizationId, UUID userId);

    @Query("""
        SELECT e.id AS id,
               e.loginAt AS loginAt,
               e.timezoneAtLogin AS timezoneAtLogin,
               e.authenticationMethod AS authenticationMethod
        FROM UserLoginEvent e
        WHERE e.organization.id = :orgId
          AND e.user.id = :userId
          AND e.loginAt >= :cutoffUtc
        ORDER BY e.loginAt ASC
    """)
    List<LoginTimestampProjection> findProjectionSince(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("cutoffUtc") Instant cutoffUtc);

    long countByOrganizationIdAndUserIdAndLoginAtGreaterThanEqual(UUID organizationId, UUID userId, Instant cutoffUtc);
}
