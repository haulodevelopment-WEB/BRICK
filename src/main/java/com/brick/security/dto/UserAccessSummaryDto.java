package com.brick.security.dto;

import com.brick.settings.dto.ManagerScopeDto;
import com.brick.settings.dto.UserPermissionOverrideDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserAccessSummaryDto {
    private UUID userId;
    private UUID employeeId;
    private String fullName;
    private String email;
    private String jobTitle;
    private String accountStatus;
    private UUID organizationId;
    private String organizationName;
    private String membershipRole;
    private String accessLevelCode;
    private String accessLevelName;
    private int accessHierarchyOrder;
    private String operationalRoleCode;
    private String operationalRoleLabel;
    private boolean platformAdmin;
    private List<ScopeRefDto> departments;
    private List<ScopeRefDto> teams;
    private List<ScopeRefDto> leadTeams;
    private List<ScopeRefDto> headedDepartments;
    private List<ManagerScopeDto> managerScopes;
    private List<UserPermissionOverrideDto> overrides;
    private Map<String, Map<String, Boolean>> effectiveModulePermissions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScopeRefDto {
        private UUID id;
        private String name;
        private String role;
    }
}
