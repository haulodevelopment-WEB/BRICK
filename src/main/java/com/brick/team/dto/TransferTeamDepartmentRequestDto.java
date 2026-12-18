package com.brick.team.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferTeamDepartmentRequestDto {
    @NotNull(message = "Target department ID is required")
    private UUID targetDepartmentId;

    private UUID newLeadEmployeeId;
    private Boolean approveCrossDepartmentLead;
    private String reason;
}
