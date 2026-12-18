package com.brick.overview.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OverviewDataDto {
    private String organizationName;
    private FilterContextDto filters;
    private KpiMetricsDto kpis;
    private PulseSummaryDto pulse;
    private List<OverviewProjectDto> projects;
    private List<OverviewDecisionDto> decisions;
    private List<OverviewDependencyDto> dependencies;
    private ExecutiveAttentionSummaryDto executiveAttention;
    private List<UpcomingDeliveryItemDto> upcomingDelivery;
    private List<OrganizationHighlightDto> organizationHighlights;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FilterContextDto {
        private String range;
        private String fromDate;
        private String toDate;
        private String teamId;
        private List<TeamFilterOptionDto> availableTeams;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamFilterOptionDto {
        private String id;
        private String name;
        private String departmentName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class KpiMetricsDto {
        private long activeProjects;
        private long pendingDecisions;
        private long blockedHandoffs;
        private long upcomingMilestones;
        private long overdueMilestones;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PulseSummaryDto {
        private String status;
        private String heading;
        private String subtext;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OverviewProjectDto {
        private String id;
        private String name;
        private String team;
        private String activityType;
        private String activityText;
        private String statusKey;
        private String statusLabel;
        private String teamCategory;
        private String dueDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OverviewDecisionDto {
        private String id;
        private String projectId;
        private String iconType;
        private String title;
        private String project;
        private String meta;
        private String team;
        private String status;
        private boolean overdue;
        private boolean canAct;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OverviewDependencyDto {
        private String id;
        private String projectId;
        private String tag;
        private String title;
        private String status;
        private String statusClass;
        private String details;
        private String team;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExecutiveAttentionSummaryDto {
        private String status;
        private String headline;
        private String subtext;
        private List<ExecutiveAttentionItemDto> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExecutiveAttentionItemDto {
        private String severity;
        private String category;
        private String title;
        private String meta;
        private String link;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpcomingDeliveryItemDto {
        private String id;
        private String title;
        private String projectId;
        private String projectName;
        private String teamName;
        private String dueDate;
        private String status;
        private boolean overdue;
        private String link;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationHighlightDto {
        private String department;
        private String text;
        private String timestamp;
        private String link;
    }
}
