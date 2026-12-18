package com.brick.department.dto;

import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateDepartmentRequestDto {
    private String name;
    private String code;
    private String description;
    private String subtitle;
    private String category;
    private String icon;
    private String coverImageUrl;
    private UUID parentDepartmentId;
    private Boolean clearParentDepartment;
    private UUID departmentHeadId;
    private Boolean clearDepartmentHead;
    private UUID assistantDepartmentHeadId;
    private Boolean clearAssistantDepartmentHead;
    private UUID reportingManagerId;
    private Boolean clearReportingManager;
    private String visibility;
    private Boolean allowTeamCreation;
    private String changeReason;
}
