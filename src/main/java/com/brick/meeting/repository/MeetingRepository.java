package com.brick.meeting.repository;

import com.brick.meeting.entity.Meeting;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingRepository extends JpaRepository<Meeting, UUID> {

    Optional<Meeting> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Meeting> findByCalendarEventIdAndOrganizationId(UUID calendarEventId, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Meeting m WHERE m.id = :id AND m.organization.id = :orgId")
    Optional<Meeting> findByIdAndOrgForUpdate(@Param("id") UUID id, @Param("orgId") UUID orgId);

    @Query("""
            SELECT DISTINCT m FROM Meeting m
            LEFT JOIN MeetingParticipant mp ON mp.meeting.id = m.id
                AND mp.removedAt IS NULL
                AND mp.responseStatus <> com.brick.meeting.enums.ParticipantResponseStatus.REMOVED
            WHERE m.organization.id = :orgId
              AND (m.organizer.id = :userId OR mp.user.id = :userId)
            ORDER BY m.startAt ASC
            """)
    List<Meeting> findAccessibleMeetings(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    @Query("""
            SELECT DISTINCT m FROM Meeting m
            LEFT JOIN MeetingParticipant mp ON mp.meeting.id = m.id
                AND mp.removedAt IS NULL
                AND mp.responseStatus <> com.brick.meeting.enums.ParticipantResponseStatus.REMOVED
            WHERE m.organization.id = :orgId
              AND (m.organizer.id = :userId OR mp.user.id = :userId)
              AND m.endAt >= :fromTs
              AND m.startAt <= :toTs
            ORDER BY m.startAt ASC
            """)
    List<Meeting> findAccessibleMeetingsInRange(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("fromTs") Instant fromTs,
            @Param("toTs") Instant toTs);
}
