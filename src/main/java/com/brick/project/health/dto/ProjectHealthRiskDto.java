package com.brick.project.health.dto;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectHealthRiskDto {
    private UUID id;
    private String riskType;
    private String severity;
    private String sourceEntityType;
    private UUID sourceEntityId;
    private String title;
    private String description;
    private String recommendation;
    private String status;
    private Instant detectedAt;
    private Instant resolvedAt;
}
