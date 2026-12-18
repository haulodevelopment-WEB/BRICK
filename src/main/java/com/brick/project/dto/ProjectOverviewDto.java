package com.brick.project.dto;

import com.brick.project.health.dto.ProjectHealthResponseDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOverviewDto {
    private String id;
    private String breadcrumb;
    private String title;
    private String description;
    private String owner;
    private String dueDate;
    private String projectType;
    private String health;
    private String healthDotColor;
    private String status;
    private String statusDotColor;

    // 01 / Project Specification
    private SpecificationDto specification;

    // 02 / Milestones
    private String milestonesSummary;
    private int milestonesCompleted;
    private int milestonesTotal;
    private List<MilestoneStageDto> milestonesList;

    // 03 / Work in Motion
    private List<WorkStatusCardDto> workInMotion;

    // 04 / Project Knowledge
    private List<ProjectDocumentDto> knowledgeDocuments;

    // Right Column: Project Health
    private int unresolvedBlockersCount;
    private String healthHeading;
    private String healthDescription;
    private ProjectHealthResponseDto healthDetails;

    // Right Column: Decision Register
    private PendingDecisionDto pendingDecision;
    private int moreDecisionsCount;

    // Right Column: Project Team
    private List<String> teamMemberInitials;
    private int totalTeamMembers;

    public static ProjectOverviewDto createDefault(String id, String name, String desc, String owner, String due, String status) {
        String pId = (id != null && !id.isBlank()) ? id : "none";
        String pName = (name != null && !name.isBlank()) ? name : "No Project Selected";
        String pDesc = (desc != null && !desc.isBlank()) ? desc : "";
        String pOwner = (owner != null && !owner.isBlank()) ? owner : "Workspace";
        String pDue = (due != null && !due.isBlank()) ? due : "";
        String pStatus = (status != null && !status.isBlank()) ? (status.equalsIgnoreCase("ACTIVE") ? "Active" : status) : "Active";

        SpecificationDto spec = SpecificationDto.builder()
                .title("")
                .objectives(List.of())
                .deliverables(List.of())
                .successCriteria(List.of())
                .projectContext(Map.of(
                        "Client", pOwner,
                        "Type", "",
                        "Focus", ""
                ))
                .build();

        return ProjectOverviewDto.builder()
                .id(pId)
                .breadcrumb("PROJECTS / " + pName.toUpperCase())
                .title(pName)
                .description(pDesc)
                .owner(pOwner)
                .dueDate(pDue)
                .projectType("")
                .health("On Track")
                .healthDotColor("green")
                .status(pStatus)
                .statusDotColor("green")
                .specification(spec)
                .milestonesSummary("00/00 COMPLETED")
                .milestonesCompleted(0)
                .milestonesTotal(0)
                .milestonesList(List.of())
                .workInMotion(List.of())
                .knowledgeDocuments(List.of())
                .unresolvedBlockersCount(0)
                .healthHeading("No unresolved blockers")
                .healthDescription("No issues reported.")
                .pendingDecision(null)
                .moreDecisionsCount(0)
                .teamMemberInitials(List.of())
                .totalTeamMembers(0)
                .build();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SpecificationDto {
        private String title;
        private List<String> objectives;
        private List<String> deliverables;
        private List<String> successCriteria;
        private Map<String, String> projectContext;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MilestoneStageDto {
        private String id;
        private String seqNum;
        private String name;
        private String status; // COMPLETED, CURRENT, UPCOMING
        private String statusLabel; // e.g. "In Progress"
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkStatusCardDto {
        private String statusKey; // Status keys: TO_DO, IN_PROGRESS, IN_REVIEW, BLOCKED
        private String statusLabel;
        private String dotColor;
        private String count;
        private String exampleTask;
        private String assigneeAvatar;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectDocumentDto {
        private String name;
        private String fileType;
        private String fileSize;
        private String iconType;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PendingDecisionDto {
        private String statusLabel;
        private String dueDateLabel;
        private String title;
        private String description;
        private String ownerName;
        private String ownerInitials;
    }
}
