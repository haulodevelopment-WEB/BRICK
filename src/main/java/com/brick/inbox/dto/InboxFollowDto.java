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
public class InboxFollowDto {
    private UUID id;
    private String entityType;
    private UUID entityId;
    private String entityTitle;
    private Instant createdAt;
}
