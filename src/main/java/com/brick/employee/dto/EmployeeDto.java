package com.brick.employee.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeDto {
    private UUID id;
    private UUID userId;
    private String employeeIdNumber;
    private String fullName;
    private String firstName;
    private String lastName;
    private String avatarUrl;
    private String initials;
    private String email;
    private String phone;
    private String jobTitle;
    private UUID departmentId;
    private String departmentName;
    private String organizationRole;
    private String operationalRole;
    private String operationalRoleLabel;
    private Integer accessLevel;
    private String accessLevelLabel;
    private String accessRoleCode;
    private String accessRoleName;
    private String roleType;
    private UUID primaryTeamId;
    private String primaryTeamName;
    private List<String> teamNames;
    private List<EmployeePlacementDto.TeamPlacementItemDto> teams;
    private UUID teamLeadEmployeeId;
    private String teamLeadName;
    private UUID departmentHeadEmployeeId;
    private String departmentHeadName;
    private UUID organizationOwnerEmployeeId;
    private String organizationOwnerName;
    private String companyName;
    private String shortBio;
    private String detailedBio;
    private String cardTheme;
    private String roleTitle;
    private String employmentType;
    private String workLocation;
    private LocalDate joiningDate;
    private LocalDate dateOfBirth;
    private String addressSummary;
    private String emergencyContactSummary;
    private UUID reportingManagerId;
    private String reportingManagerName;
    private String reportingManagerRoleName;
    private boolean unassigned;
    private String status;
    private int responsibilitiesCount;
    private List<EmployeeResponsibilityDto> responsibilities;
}
