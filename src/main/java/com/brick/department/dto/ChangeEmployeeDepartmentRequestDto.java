package com.brick.department.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChangeEmployeeDepartmentRequestDto {
    @NotNull(message = "Target department ID is required")
    private UUID targetDepartmentId;

    private LocalDate effectiveDate;
    private String reason;
    private String additionalNotes;
    private String newJobTitle;
    private String departmentRole;
    private String responsibility;
    private String teamAction; // REMOVE_OLD_TEAMS, KEEP_CROSS_DEPT, MOVE_TO_TARGET_TEAM, LEAVE_UNASSIGNED
    private UUID targetTeamId;
    private List<UUID> removeTeamIds;
}
