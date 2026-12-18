package com.brick.project.dto;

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
public class ProjectStatusHistoryDto {
    private UUID id;
    private UUID projectId;
    private String oldStatus;
    private String newStatus;
    private UUID changedByUserId;
    private String changedByName;
    private String changeReason;
    private Instant changedAt;
}
