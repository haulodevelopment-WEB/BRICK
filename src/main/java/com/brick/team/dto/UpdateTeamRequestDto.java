package com.brick.team.dto;

import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateTeamRequestDto {
    private String name;
    private String code;
    private String description;
    private UUID departmentId;
    private String category;
    private String icon;
    private String logoUrl;
    private UUID assistantTeamLeadId;
    private Boolean clearAssistantTeamLead;
    private UUID reportingManagerId;
    private Boolean clearReportingManager;
    private String visibility;
    private String reason;
}
