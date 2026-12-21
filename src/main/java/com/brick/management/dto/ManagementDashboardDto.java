package com.brick.management.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManagementDashboardDto {

    private long totalUsers;
    private long activeUsers;
    private long inactiveOrSuspendedUsers;

    private long totalOrganizations;
    private long organizationAccounts;
    private long personalAccounts;
    private long activeOrganizations;

    private long totalEmployees;
    private long totalDepartments;
    private long totalTeams;
    private long totalProjects;
    private long totalTasks;

    private double avgMembersPerOrganization;
    private String largestOrgName;
    private long largestOrgMemberCount;

    private Instant generatedAt;

    private List<BreakdownItemDto> organizationsBySize;
    private List<BreakdownItemDto> organizationsByIndustry;
    private List<BreakdownItemDto> organizationsByStatus;
    private List<BreakdownItemDto> usersByStatus;

    private List<OrganizationSummaryDto> organizations;
    private List<UserSummaryDto> recentUsers;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BreakdownItemDto {
        private String label;
        private long count;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationSummaryDto {
        private UUID id;
        private String name;
        private String accountType;
        private String industry;
        private String companySize;
        private String status;
        private String organizationEmail;
        private long memberCount;
        private long employeeCount;
        private long departmentCount;
        private long teamCount;
        private long projectCount;
        private long taskCount;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserSummaryDto {
        private UUID id;
        private String fullName;
        private String email;
        private String status;
        private long organizationCount;
        private Instant lastLoginAt;
        private Instant createdAt;
    }
}
