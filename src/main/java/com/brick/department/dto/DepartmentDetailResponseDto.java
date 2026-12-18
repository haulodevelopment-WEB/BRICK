package com.brick.department.dto;

import com.brick.employee.dto.DepartmentDto;
import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentDetailResponseDto {
    private DepartmentDto department;
    private List<DepartmentDto> subDepartments;
    private List<DepartmentHeadHistoryDto> headHistory;
    private List<DepartmentActivityDto> recentActivity;
    private Capabilities capabilities;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Capabilities {
        private boolean canEdit;
        private boolean canArchive;
        private boolean canCreateTeam;
        private boolean canManageMembers;
        private boolean canChangeHead;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentHeadHistoryDto {
        private UUID id;
        private UUID employeeId;
        private String employeeName;
        private String employeeInitials;
        private String roleType;
        private boolean active;
        private String assignedByName;
        private Instant assignedAt;
        private Instant endedAt;
        private String changeReason;
    }
}
