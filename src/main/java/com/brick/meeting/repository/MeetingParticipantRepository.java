package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingParticipant;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingParticipantRepository extends JpaRepository<MeetingParticipant, UUID> {

    @Query("""
            SELECT mp FROM MeetingParticipant mp
            JOIN FETCH mp.user u
            WHERE mp.meeting.id = :meetingId
              AND mp.removedAt IS NULL
              AND mp.responseStatus <> com.brick.meeting.enums.ParticipantResponseStatus.REMOVED
            ORDER BY CASE mp.participantRole
                WHEN com.brick.meeting.enums.ParticipantRole.ORGANIZER THEN 0
                WHEN com.brick.meeting.enums.ParticipantRole.REQUIRED THEN 1
                ELSE 2 END, mp.invitedAt ASC
            """)
    List<MeetingParticipant> findActiveByMeetingId(@Param("meetingId") UUID meetingId);

    @Query("""
            SELECT mp FROM MeetingParticipant mp
            WHERE mp.meeting.id = :meetingId
              AND mp.user.id = :userId
              AND mp.removedAt IS NULL
              AND mp.responseStatus <> com.brick.meeting.enums.ParticipantResponseStatus.REMOVED
            """)
    Optional<MeetingParticipant> findActiveByMeetingIdAndUserId(
            @Param("meetingId") UUID meetingId,
            @Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT mp FROM MeetingParticipant mp
            WHERE mp.meeting.id = :meetingId
              AND mp.user.id = :userId
              AND mp.removedAt IS NULL
              AND mp.responseStatus <> com.brick.meeting.enums.ParticipantResponseStatus.REMOVED
            """)
    Optional<MeetingParticipant> findActiveByMeetingIdAndUserIdForUpdate(
            @Param("meetingId") UUID meetingId,
            @Param("userId") UUID userId);
}
