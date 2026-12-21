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
    private UUID departmentHeadId;
    private Boolean clearDepartmentHead;
    private UUID assistantDepartmentHeadId;
    private Boolean clearAssistantDepartmentHead;
    private String visibility;
    private Boolean allowTeamCreation;
    private String changeReason;
}
