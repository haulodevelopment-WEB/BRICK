package com.brick.project.health.dto;

import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectHealthResponseDto {
    private UUID projectId;
    private String projectName;
    private String projectStatus;
    private int healthScore;
    private String healthStatus;
    private String healthStatusLabel;
    private String healthDotColor;
    private String summaryHeading;
    private String summaryDescription;
    private int openBlockersCount;
    private int overdueTasksCount;
    private int totalTasksCount;
    private int completedTasksCount;
    private int inProgressTasksCount;
    private int blockedTasksCount;
    private int notStartedTasksCount;
    private double taskCompletionPct;
    private double schedulePerformancePct;
    private double expectedProgressPct;
    private String missingDataReason;
    private boolean overrideApplied;
    private String overrideReason;
    private String calculationVersion;
    private Instant calculatedAt;
    private List<String> topReasons;
    private List<String> recommendations;
    private List<ProjectHealthFactorDto> factors;
    private List<ProjectHealthRiskDto> risks;
    private List<ProjectHealthHistoryDto> history;
}
