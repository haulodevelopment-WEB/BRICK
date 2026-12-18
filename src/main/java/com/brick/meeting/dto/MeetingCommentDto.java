package com.brick.meeting.dto;

import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingCommentDto {
    private UUID id;
    private UUID meetingId;
    private UUID parentCommentId;
    private String commentType;
    private String content;
    @Builder.Default
    private List<MentionTokenDto> mentions = new ArrayList<>();
    private UUID authorUserId;
    private String authorName;
    private String authorInitials;
    private String authorAvatarUrl;
    @Builder.Default
    private List<ParticipantRefDto> recipients = new ArrayList<>();
    @Builder.Default
    private List<MeetingAttachmentDto> attachments = new ArrayList<>();
    @Builder.Default
    private List<MeetingCommentDto> replies = new ArrayList<>();
    private Instant createdAt;
    private Instant editedAt;
    private boolean editable;
    private boolean deletable;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ParticipantRefDto {
        private UUID userId;
        private String fullName;
        private String initials;
        private String avatarUrl;
    }
}
