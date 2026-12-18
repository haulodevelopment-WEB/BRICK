package com.brick.team.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeamReportsDto {

    private UUID teamId;
    private String teamName;
    private int activeMembers;
    private int totalProjects;
    private int totalTasks;
    private int completedTasks;
    private int inProgressTasks;
    private int blockedTasks;
    private int overdueTasks;
    private double completionRatePercent;
    private List<MemberWorkloadItem> memberWorkload;
    private List<TaskPriorityBreakdown> priorityBreakdown;
    private List<DeadlineTaskItem> upcomingAndOverdueTasks;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MemberWorkloadItem {
        private UUID employeeId;
        private UUID userId;
        private String fullName;
        private String memberRole;
        private int assignedTasks;
        private int openTasks;
        private int completedTasks;
        private int overdueTasks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskPriorityBreakdown {
        private String priority;
        private int total;
        private int open;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DeadlineTaskItem {
        private UUID id;
        private String taskKey;
        private String title;
        private String status;
        private String priority;
        private String assigneeName;
        private String projectName;
        private LocalDate dueDate;
        private boolean overdue;
    }
}
