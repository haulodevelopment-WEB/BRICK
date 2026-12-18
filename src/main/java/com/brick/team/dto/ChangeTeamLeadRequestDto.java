package com.brick.team.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChangeTeamLeadRequestDto {
    @NotNull(message = "New Team Lead ID is required")
    private UUID newLeadEmployeeId;

    private UUID assistantTeamLeadId;
    private Boolean clearAssistantTeamLead;
    private String reason;
}
