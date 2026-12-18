package com.brick.team.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeamDepartmentTransferPreviewDto {
    private UUID teamId;
    private String teamName;
    private UUID currentDepartmentId;
    private String currentDepartmentName;
    private UUID targetDepartmentId;
    private String targetDepartmentName;
    private UUID teamLeadId;
    private String teamLeadName;
    private boolean leadEligibleInTarget;
    private int totalActiveMembers;
    private int membersInTargetCount;
    private List<MemberRef> crossDepartmentMembers;
    private List<String> affectedProjects;
    private List<CandidateLead> eligibleTargetLeads;
    private boolean canTransfer;
    private boolean requiresLeadDecision;
    private String blockingReason;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MemberRef {
        private UUID employeeId;
        private String name;
        private String memberRole;
        private String departmentName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CandidateLead {
        private UUID employeeId;
        private String name;
        private String jobTitle;
    }
}
