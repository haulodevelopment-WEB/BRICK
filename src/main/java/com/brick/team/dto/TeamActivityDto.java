package com.brick.team.dto;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeamActivityDto {
    private UUID id;
    private UUID teamId;
    private UUID actorUserId;
    private String actorName;
    private String actionType;
    private String summary;
    private String metadataJson;
    private Instant createdAt;
}
