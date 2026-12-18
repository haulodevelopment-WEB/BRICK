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
public class InboxMuteDto {
    private UUID id;
    private UUID threadId;
    private String threadTitle;
    private String entityType;
    private UUID entityId;
    private Instant mutedUntil;
    private Instant createdAt;
}
