package com.brick.workspace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkspaceDataDto {

    private ContinueWorkingDto continueWorking;
    private KnowledgeIndexDto knowledgeIndex;
    @Builder.Default
    private List<RecentItemDto> recentItems = new ArrayList<>();
    private DeskCountsDto desk;
    @Builder.Default
    private List<ShortcutDto> shortcuts = new ArrayList<>();
    @Builder.Default
    private List<WorkspaceDocumentDto> documents = new ArrayList<>();
    private WorkspaceStatsDto stats;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ContinueWorkingDto {
        private String id;
        private String title;
        private String section;
        private String lastEdited;
        private String status;
        private String description;
        private int completion;
        private String url;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class KnowledgeIndexDto {
        private long personalCount;
        private long teamCount;
        private long projectsCount;
        private long companyCount;
        @Builder.Default
        private List<String> personalFiles = new ArrayList<>();
        @Builder.Default
        private List<String> teamFiles = new ArrayList<>();
        @Builder.Default
        private List<String> projectFiles = new ArrayList<>();
        @Builder.Default
        private List<String> companyFiles = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentItemDto {
        private String id;
        private String time;
        private String dayLabel;
        private String dotColor;
        private String type;
        private String author;
        private String action;
        private String docTitle;
        private String subMeta;
        private String url;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DeskCountsDto {
        private long drafts;
        private long review;
        private long recent;
        private long starred;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ShortcutDto {
        private String id;
        private String label;
        private String type;
        private String url;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkspaceDocumentDto {
        private String id;
        private String docNumber;
        private String title;
        private String category;
        private String categoryKey;
        private String fileType;
        private String description;
        private String author;
        private String updatedLabel;
        private long updatedEpochMillis;
        private boolean pinned;
        private String projectId;
        private String projectName;
        private String url;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkspaceStatsDto {
        private long totalDocs;
        private long totalMembers;
        private long updatesToday;
        private long activeProjects;
    }
}
