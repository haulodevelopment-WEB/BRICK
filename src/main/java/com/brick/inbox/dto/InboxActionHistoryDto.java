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
public class InboxActionHistoryDto {
    private UUID id;
    private String actionName;
    private String previousStatus;
    private String newStatus;
    private UUID actorUserId;
    private String actorName;
    private String actorInitials;
    private String comment;
    private Instant createdAt;
    private String timeAgo;
}
