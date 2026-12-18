package com.brick.inbox.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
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
public class InboxItemDto {
    private UUID id;
    private UUID eventId;
    private String notificationType;
    private String structuredCategory;
    private String inboxSection;
    private String section;
    private String category;
    private String filterType;
    private String itemType;
    private String priority;
    private String entityType;
    private UUID entityId;
    private UUID threadId;
    private UUID inboxActionId;
    private InboxActionDto action;
    private String title;
    private String subtitle;
    private String quote;
    private String description;
    private String projectTitle;
    private UUID projectId;
    private String requesterName;
    private String requesterInitials;
    private String actorName;
    private String supportingDocTitle;
    private UUID supportingDocId;
    private String dueDateStr;
    private String actionLabel;
    private String actionUrl;

    @JsonProperty("isRead")
    private boolean isRead;

    @JsonProperty("isArchived")
    private boolean isArchived;

    @JsonProperty("isSnoozed")
    private boolean isSnoozed;

    private Instant snoozedUntil;

    @JsonProperty("isMuted")
    private boolean isMuted;

    @JsonProperty("isFollowing")
    private boolean isFollowing;

    private int sortOrder;
    private String timeAgo;
    private Instant readAt;
    private Instant archivedAt;
    private Instant createdAt;
    private List<String> availableActions;

    @JsonProperty("read")
    public boolean isReadProperty() {
        return isRead;
    }

    @JsonProperty("archived")
    public boolean isArchivedProperty() {
        return isArchived;
    }

    @JsonProperty("snoozed")
    public boolean isSnoozedProperty() {
        return isSnoozed;
    }

    @JsonProperty("muted")
    public boolean isMutedProperty() {
        return isMuted;
    }
}
