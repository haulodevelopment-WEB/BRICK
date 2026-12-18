package com.brick.inbox.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateInboxItemRequestDto {
    private String title;
    private String subtitle;
    private String quote;
    private String description;
    private String section;
    private String inboxSection;
    private String category;
    private String structuredCategory;
    private String filterType;
    private String itemType;
    private String notificationType;
    private String priority;
    private String projectTitle;
    private UUID projectId;
    private String requesterName;
    private String requesterInitials;
    private String supportingDocTitle;
    private UUID supportingDocId;
    private String dueDateStr;
    private String actionLabel;
    private String actionUrl;
    private UUID targetUserId;
    private String entityType;
    private UUID entityId;
    private UUID threadId;
    private UUID eventId;
    private String actionType;
    private Instant dueAt;
}
