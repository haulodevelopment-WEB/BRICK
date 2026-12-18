package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingCommentRepository extends JpaRepository<MeetingComment, UUID> {

    Optional<MeetingComment> findByIdAndMeetingIdAndOrganizationId(UUID id, UUID meetingId, UUID organizationId);

    /**
     * Defense-in-depth comment visibility query:
     * returns non-deleted PUBLIC comments OR PRIVATE comments where caller is the author
     * or an explicit row in meeting_comment_recipients.
     */
    @Query("""
            SELECT DISTINCT c FROM MeetingComment c
            JOIN FETCH c.author a
            WHERE c.meeting.id = :meetingId
              AND c.organization.id = :orgId
              AND c.deletedAt IS NULL
              AND (
                    c.commentType = com.brick.meeting.enums.MeetingCommentType.PUBLIC
                    OR c.author.id = :viewerUserId
                    OR EXISTS (
                        SELECT 1 FROM MeetingCommentRecipient r
                        WHERE r.comment.id = c.id AND r.recipient.id = :viewerUserId
                    )
              )
            ORDER BY c.createdAt ASC
            """)
    List<MeetingComment> findVisibleCommentsForUser(
            @Param("meetingId") UUID meetingId,
            @Param("orgId") UUID orgId,
            @Param("viewerUserId") UUID viewerUserId);

    @Query("""
            SELECT DISTINCT c FROM MeetingComment c
            JOIN FETCH c.meeting m
            WHERE c.organization.id = :orgId
              AND c.deletedAt IS NULL
              AND (
                    c.commentType = com.brick.meeting.enums.MeetingCommentType.PUBLIC
                    OR c.author.id = :viewerUserId
                    OR EXISTS (
                        SELECT 1 FROM MeetingCommentRecipient r
                        WHERE r.comment.id = c.id AND r.recipient.id = :viewerUserId
                    )
              )
              AND EXISTS (
                    SELECT 1 FROM MeetingParticipant mp
                    WHERE mp.meeting.id = m.id
                      AND mp.user.id = :viewerUserId
                      AND mp.removedAt IS NULL
                      AND mp.responseStatus <> com.brick.meeting.enums.ParticipantResponseStatus.REMOVED
              )
              AND LOWER(c.content) LIKE LOWER(CONCAT('%', :q, '%'))
            """)
    List<MeetingComment> searchVisibleCommentsForUser(
            @Param("orgId") UUID orgId,
            @Param("viewerUserId") UUID viewerUserId,
            @Param("q") String q);
}
