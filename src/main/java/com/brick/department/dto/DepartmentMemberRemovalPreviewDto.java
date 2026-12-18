package com.brick.department.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepartmentMemberRemovalPreviewDto {
    private UUID employeeId;
    private String employeeName;
    private UUID departmentId;
    private String departmentName;
    private boolean departmentHead;
    private List<String> ledTeams;
    private List<DepartmentTransferPreviewDto.TeamRef> departmentTeams;
    private long activeProjectCount;
    private long activeTaskCount;
    private boolean canRemoveDirectly;
    private String blockingReason;
}
