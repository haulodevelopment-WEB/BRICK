package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingCommentRecipient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MeetingCommentRecipientRepository extends JpaRepository<MeetingCommentRecipient, UUID> {

    @Query("""
            SELECT r FROM MeetingCommentRecipient r
            JOIN FETCH r.recipient u
            WHERE r.comment.id IN :commentIds
            """)
    List<MeetingCommentRecipient> findByCommentIdIn(@Param("commentIds") Collection<UUID> commentIds);

    boolean existsByCommentIdAndRecipientId(UUID commentId, UUID recipientId);
}
