package com.brick.project.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferProjectTeamRequestDto {
    private UUID targetDepartmentId;
    private UUID targetTeamId;
    private UUID newTeamLeadId;
    private Boolean approveCrossTeamLead;
    private Boolean preservePreviousTeamLimitedAccess;
    private Boolean preserveExistingAccessGrants;
    private String reason;
}
