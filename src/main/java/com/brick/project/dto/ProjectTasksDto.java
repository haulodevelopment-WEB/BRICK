package com.brick.project.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectTasksDto {
    private String id;
    private String breadcrumb;
    private String title;
    private String owner;
    private String dueDate;
    private String status;

    // 01 / Work Status Summary
    private WorkStatusSummaryDto workStatus;

    // 02 / Work Register Task Groups
    private List<TaskGroupDto> taskGroups;

    // Right Column: Current Milestone
    private CurrentMilestoneDto currentMilestone;

    // Right Column: Blocked Tasks
    private List<BlockedTaskDto> blockedTasks;

    // Right Column: Tasks by Milestone
    private List<MilestoneSummaryDto> tasksByMilestone;

    // Right Column: Linked from Project Knowledge
    private List<KnowledgeDocDto> linkedKnowledge;

    // Right Column: Quick Actions
    private List<QuickActionDto> quickActions;

    public static ProjectTasksDto createDefault(String id, String name, String owner, String due, String status) {
        String pId = (id != null && !id.isBlank()) ? id : "none";
        String pName = (name != null && !name.isBlank()) ? name : "No Project Selected";
        String pOwner = (owner != null && !owner.isBlank()) ? owner : "Workspace";
        String pDue = (due != null && !due.isBlank()) ? due : "";
        String pStatus = (status != null && !status.isBlank()) ? (status.equalsIgnoreCase("ACTIVE") ? "Active" : status) : "Active";

        WorkStatusSummaryDto workStatus = WorkStatusSummaryDto.builder()
                .totalTasks(0)
                .todoCount(0)
                .todoPercent("0%")
                .inProgressCount(0)
                .inProgressPercent("0%")
                .inReviewCount(0)
                .inReviewPercent("0%")
                .completedCount(0)
                .completedPercent("0%")
                .blockedCount(0)
                .blockedSubtitle("of 0 tasks")
                .build();

        List<QuickActionDto> quickActions = List.of(
                QuickActionDto.builder().actionKey("create_task").title("Create new task").icon("plus").build()
        );

        return ProjectTasksDto.builder()
                .id(pId)
                .breadcrumb("PROJECTS / " + pName.toUpperCase())
                .title(pName)
                .owner(pOwner)
                .dueDate(pDue)
                .status(pStatus)
                .workStatus(workStatus)
                .taskGroups(List.of())
                .currentMilestone(null)
                .blockedTasks(List.of())
                .tasksByMilestone(List.of())
                .linkedKnowledge(List.of())
                .quickActions(quickActions)
                .build();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkStatusSummaryDto {
        private int totalTasks;
        private int todoCount;
        private String todoPercent;
        private int inProgressCount;
        private String inProgressPercent;
        private int inReviewCount;
        private String inReviewPercent;
        private int completedCount;
        private String completedPercent;
        private int blockedCount;
        private String blockedSubtitle;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskGroupDto {
        private String key;
        private String label;
        private int count;
        private String dotColor;
        private boolean isCheckIcon;
        private boolean isExpanded;
        private List<TaskItemDto> tasks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskItemDto {
        private String id;
        private String title;
        private String milestone;
        private int subtasksCount;
        private int linkedDocsCount;
        private String assigneeInitials;
        private String assigneeName;
        private String assigneeColor;
        private String priority;
        private String priorityStyle; // high, medium, low
        private String dueDate;
        private String dueDateColor;
        private int attachmentsCount;
        private boolean isBlocked;
        private String blockerReason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CurrentMilestoneDto {
        private String number;
        private String name;
        private int activeTasksCount;
        private int blockedTasksCount;
        private int progressPercent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BlockedTaskDto {
        private String id;
        private String title;
        private String reason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MilestoneSummaryDto {
        private String num;
        private String title;
        private int count;
        private boolean isActive;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class KnowledgeDocDto {
        private String title;
        private int linkedTasksCount;
        private String icon; // file, link
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuickActionDto {
        private String actionKey;
        private String title;
        private String icon;
    }
}
