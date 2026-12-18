package com.brick.department.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssignDepartmentMembersRequestDto {
    @NotEmpty(message = "At least one employee must be selected")
    private List<UUID> memberIds;

    private String departmentRole;
    private String responsibility;
    private Boolean confirmReassign;
    private String reason;
}
