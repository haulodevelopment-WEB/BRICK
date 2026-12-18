package com.brick.department.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentTransferPreviewDto {
    private UUID employeeId;
    private String employeeName;
    private UUID currentDepartmentId;
    private String currentDepartmentName;
    private UUID targetDepartmentId;
    private String targetDepartmentName;
    private boolean canTransfer;
    private String blockingReason;
    private List<TeamRef> ledTeams;
    private List<TeamRef> activeTeamMemberships;
    private List<String> activeProjects;
    private long pendingTasksCount;
    private List<String> pendingTaskTitles;
    private List<String> ownedProjectNames;
    private List<TeamRef> targetDepartmentTeams;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamRef {
        private UUID id;
        private String code;
        private String name;
        private String memberRole;
    }
}
