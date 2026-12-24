package com.brick.dashboard.dto;

import com.brick.checklist.dto.ChecklistDtos.WelcomeChecklistResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardDataDto {
    private String accountType;
    private String workspaceBreadcrumb;
    private String currentDateLabel;
    private String dayNumber;
    private String dayOfWeek;
    private String month;
    private String year;
    private HeroPriorityDto heroPriority;
    private String taskScope;
    private List<DashboardAssignedProjectDto> assignedProjects;
    private List<PriorityTaskDto> nowTasks;
    private List<PriorityTaskDto> nextTasks;
    private List<PriorityTaskDto> laterTasks;
    private String nowSoftHint;
    private List<ActivityItemDto> activities;
    private List<ScheduleItemDto> schedule;
    private List<AttentionAlertDto> attentionItems;
    private DailyUpdateSummaryDto dailyUpdateSummary;
    private List<TodayChecklistSummary> todayChecklists;
    private List<PinnedNoteSummary> pinnedNotes;
    private WelcomeChecklistResponse welcomeChecklist;
    private WeeklyReviewPrompt weeklyReviewPrompt;
    private Integer todayLoggedMinutes;
    private Boolean dailyCheckinEnabled;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TodayChecklistSummary {
        private String id;
        private String title;
        private String recurrence;
        private boolean pinned;
        private int totalItems;
        private int completedItems;
        private int completionPercent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PinnedNoteSummary {
        private String id;
        private String title;
        private String preview;
        private String color;
        private String projectName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WeeklyReviewPrompt {
        private boolean show;
        private String isoWeek;
        private String message;
    }
}
