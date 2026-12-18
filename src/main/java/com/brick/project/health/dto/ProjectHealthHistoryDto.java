package com.brick.project.health.dto;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectHealthHistoryDto {
    private UUID id;
    private Integer previousScore;
    private int newScore;
    private String previousStatus;
    private String newStatus;
    private String reason;
    private Instant calculatedAt;
}
