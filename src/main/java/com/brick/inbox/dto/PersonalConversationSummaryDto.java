package com.brick.inbox.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonalConversationSummaryDto {
    private UUID id;
    private String subject;
    private String conversationType;
    private String messageTypeLabel;
    private UUID senderUserId;
    private String senderName;
    private String senderInitials;
    private String senderAvatarUrl;
    private String preview;
    private String relatedEntityType;
    private UUID relatedEntityId;
    private String relatedEntityTitle;
    private String relatedEntityUrl;
    private boolean unread;
    private long unreadCount;
    private boolean archived;
    private boolean muted;
    private boolean hasAttachments;
    private long attachmentCount;
    private boolean hasRequest;
    private String requestStatus;
    private String requestPriority;
    private Instant requestDueAt;
    private String requestDueStr;
    private List<PersonalParticipantDto> participants;
    private Instant lastActivityAt;
    private String timeAgo;
    private Instant createdAt;
}
