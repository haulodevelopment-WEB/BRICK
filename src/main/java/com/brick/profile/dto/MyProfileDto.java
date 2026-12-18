package com.brick.profile.dto;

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
public class MyProfileDto {
    private UUID userId;
    private UUID employeeId;
    private String employeeCode;
    private String fullName;
    private String firstName;
    private String middleName;
    private String lastName;
    private String displayName;
    private String workEmail;
    private String personalEmail;
    private String phoneNumber;
    private String alternatePhone;
    private String avatarUrl;
    private String initials;
    private String jobTitle;
    private String roleTitle;
    private UUID organizationId;
    private String organizationName;
    private String organizationRole;
    private String operationalRole;
    private String operationalRoleLabel;
    private String accountStatus;
    private UUID departmentId;
    private String departmentName;
    private DepartmentSummaryDto department;
    private String teamName;
    private List<TeamMembershipSummaryDto> teams;
    private String bio;
    private LocalDate dateOfBirth;
    private String gender;
    private LocalDate joiningDate;
    private String employmentType;
    private String reportingManagerName;
    private String workLocation;
    private String timezone;
    private String shareProfileUrl;
    private int profileCompletionPercent;
    private List<String> missingProfileFields;
    private boolean mustCompleteProfile;
    private AddressDto address;
    private EmergencyContactDto emergencyContact;
    private EmployeePrivacyDto privacy;
    private WorkSummaryDto workSummary;
    private ProfileTabsDto tabs;
    private ProfilePermissionsDto permissions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentSummaryDto {
        private UUID id;
        private String name;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkSummaryDto {
        private long totalProjects;
        private long completedProjects;
        private long activeProjects;
        private long totalTasks;
        private long completedTasks;
        private long pendingTasks;
        private long overdueTasks;
        private Double onTimeCompletionRate;
        private long totalTrackedMinutes;
        private double trackedHours;
        private Double averageTaskCompletionHours;
        private String averageTaskCompletionLabel;
        private Double averageProjectCompletionDays;
        private String averageProjectCompletionLabel;
        private boolean hasPerformanceData;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileTabsDto {
        private boolean showMyTeamTab;
        private boolean canManageMyTeam;
        private String myTeamTabLabel;
        private boolean showMyDepartmentTab;
        private boolean showOrganizationPerformanceTab;
        private boolean showHrTab;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamMembershipSummaryDto {
        private UUID teamId;
        private String teamName;
        private String departmentName;
        private String teamLeadName;
        private boolean teamLead;
        private LocalDate joinedDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AddressDto {
        private String streetAddress;
        private String city;
        private String state;
        private String country;
        private String postalCode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmergencyContactDto {
        private String contactName;
        private String relationship;
        private String phoneNumber;
        private String alternatePhone;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfilePermissionsDto {
        private boolean canEditName;
        private boolean canEditPersonalDetails;
        private boolean canEditWorkEmail;
        private boolean canEditEmploymentFields;
        private boolean canEditAvatar;
        private boolean canEditCredentials;
        private boolean canViewPerformance;
        private boolean canManageTeam;
        private boolean canManageDepartment;
        private boolean canManageOrganization;
        private boolean canViewHrRecords;
    }
}
