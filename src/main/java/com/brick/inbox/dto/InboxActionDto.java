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
public class InboxActionDto {
    private UUID id;
    private UUID inboxItemId;
    private String actionType;
    private String status;
    private String title;
    private String description;
    private UUID assignedToUserId;
    private String assignedToName;
    private String assignedToInitials;
    private UUID requestedByUserId;
    private String requestedByName;
    private String requestedByInitials;
    private String relatedEntityType;
    private UUID relatedEntityId;
    private Instant dueAt;
    private Instant completedAt;
    private String completedByName;
    private String decisionComment;
    private boolean canAct;
    private List<String> availableActions;
    private List<InboxActionHistoryDto> history;
    private Instant createdAt;
    private Instant updatedAt;
    private String timeAgo;
}
