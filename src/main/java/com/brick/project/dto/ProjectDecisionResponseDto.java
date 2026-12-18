package com.brick.project.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
public class ProjectDecisionResponseDto {
    private UUID id;
    private UUID projectId;
    private String decisionCode;
    private String title;
    private String subTitle;
    private String description;
    private String status;
    private LocalDate dueDate;
    private UUID deciderId;
    private String deciderName;
    private String actionLabel;
    private Instant decidedAt;
    private Instant createdAt;
}
