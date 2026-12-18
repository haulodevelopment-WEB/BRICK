package com.brick.project.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectReportSummaryDto {
    private UUID projectId;
    private String projectCode;
    private String projectName;
    private String departmentName;
    private String teamName;
    private String status;
    private String visibilityScope;
    private LocalDate startDate;
    private LocalDate dueDate;
    private int progressPercent;
    private int totalTasks;
    private int completedTasks;
    private int inProgressTasks;
    private int blockedTasks;
    private int overdueTasks;
    private int totalMilestones;
    private int completedMilestones;
    private int activeMembersCount;
    private int activeGrantsCount;
}
