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
public class PersonalRequestDto {
    private UUID id;
    private UUID conversationId;
    private UUID messageId;
    private UUID inboxActionId;
    private String title;
    private String description;
    private String status;
    private String priority;
    private Instant dueAt;
    private String dueDateStr;
    private UUID requestedByUserId;
    private String requestedByName;
    private String requestedByInitials;
    private UUID assignedToUserId;
    private String assignedToName;
    private String assignedToInitials;
    private Instant completedAt;
    private String completedByName;
    private String relatedEntityType;
    private UUID relatedEntityId;
    private String relatedEntityTitle;
    private String relatedEntityUrl;
    private List<String> availableTransitions;
    private List<PersonalRequestHistoryDto> history;
    private Instant createdAt;
    private Instant updatedAt;
    private String timeAgo;
}
