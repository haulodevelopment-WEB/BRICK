package com.brick.security.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class RoleManagementDto {

    private RoleManagementDto() {
    }

    @Data
    @Builder
    public static class RoleSummaryDto {
        private UUID id;
        private String code;
        private String name;
        private String description;
        private String roleType; // SYSTEM, CUSTOM
        private Integer accessLevel; // 1..5 (null when operationalTierType == CUSTOM)
        private String operationalTierType; // PREDEFINED, CUSTOM
        private UUID customTierId;
        private String customTierName;
        private String customTierDescription;
        private String referenceLevel; // L1..L5
        private String hierarchyPosition;
        private String accessScope; // PERSONAL, ASSIGNED_TEAM, DEPARTMENT, ASSIGNED_PROJECTS, ORGANIZATION
        private Boolean isProtected;
        private String colorHex;
        private String iconName;
        private String status; // ACTIVE, ARCHIVED
        private Integer sortOrder;
        private long assignedUserCount;
        private long permissionCount;
        private Instant createdAt;
        private Instant updatedAt;
        private Instant archivedAt;
        private Boolean canEdit;
        private Boolean canDuplicate;
        private Boolean canArchive;
        private Boolean canRestore;
        private Boolean canAssignUsers;
    }

    @Data
    @Builder
    public static class RoleListResponseDto {
        private int totalCount;
        private int allCount;
        private int systemCount;
        private int customCount;
        private int archivedCount;
        private boolean canCreateRole;
        private boolean canManageRoles;
        private boolean canAssignRoles;
        private List<RoleSummaryDto> roles;
    }

    @Data
    @Builder
    public static class PermissionItemDto {
        private String code;
        private String moduleName;
        private String name;
        private String description;
        private String riskLevel;
        private String dependsOnCode;
        private Boolean systemPermission;
        private Boolean enabled;
        private Integer sortOrder;
    }

    @Data
    @Builder
    public static class PermissionCatalogGroupDto {
        private String moduleName;
        private int totalCount;
        private int enabledCount;
        private List<PermissionItemDto> permissions;
    }

    @Data
    @Builder
    public static class AssignedUserRoleDto {
        private UUID userId;
        private UUID employeeId;
        private String fullName;
        private String email;
        private String jobTitle;
        private String departmentName;
        private String teamName;
        private String avatarUrl;
        private String organizationRole;
        private String assignedByName;
        private Instant assignedAt;
        private Instant effectiveFrom;
        private String status;
    }

    @Data
    @Builder
    public static class RoleScopeItemDto {
        private UUID id;
        private String scopeType;
        private UUID scopeResourceId;
        private String scopeResourceName;
    }

    @Data
    @Builder
    public static class RoleHistoryItemDto {
        private UUID id;
        private String actionType;
        private String actorName;
        private String actorEmail;
        private String previousSummary;
        private String newSummary;
        private String permissionsAdded;
        private String permissionsRemoved;
        private Integer affectedUserCount;
        private String reason;
        private Instant createdAt;
    }

    @Data
    @Builder
    public static class RoleDetailDto {
        private RoleSummaryDto role;
        private String createdByName;
        private String updatedByName;
        private List<PermissionCatalogGroupDto> permissionGroups;
        private List<String> enabledPermissionCodes;
        private List<AssignedUserRoleDto> assignedUsers;
        private List<RoleScopeItemDto> scopeAssignments;
        private List<RoleHistoryItemDto> history;
    }

    @Data
    public static class CreateOrUpdateRoleRequestDto {
        private String name;
        private String description;
        private String accessScope;
        private Integer accessLevel;
        private String operationalTierType; // PREDEFINED, CUSTOM
        private UUID customTierId;
        private String customTierName;
        private String customTierDescription;
        private String referenceLevel; // L1..L5
        private String hierarchyPosition;
        private String colorHex;
        private String iconName;
        private List<String> permissionCodes;
        private List<UUID> scopeResourceIds;
        private String reason;
    }

    @Data
    @Builder
    public static class RoleEditPreviewDto {
        private UUID roleId;
        private String roleName;
        private String currentScope;
        private String proposedScope;
        private long affectedUserCount;
        private List<String> permissionsAdded;
        private List<String> permissionsRemoved;
        private List<String> dependencyWarnings;
        private List<String> highRiskPermissionsAdded;
    }

    @Data
    public static class DuplicateRoleRequestDto {
        private String name;
        private String description;
        private String accessScope;
        private String colorHex;
        private String iconName;
    }

    @Data
    public static class ArchiveRoleRequestDto {
        private String reason;
    }

    @Data
    public static class AssignUserRoleRequestDto {
        private UUID roleId;
        private String reason;
    }

    @Data
    @Builder
    public static class EffectivePermissionsDto {
        private UUID userId;
        private String fullName;
        private String email;
        private UUID roleId;
        private String roleCode;
        private String roleName;
        private String roleType;
        private Integer accessLevel;
        private String accessScope;
        private List<String> permissionCodes;
        private List<PermissionCatalogGroupDto> permissionGroups;
    }

    @Data
    @Builder
    public static class CustomOperationalTierDto {
        private UUID id;
        private String name;
        private String description;
        private String referenceLevel;
        private String hierarchyPosition;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    public static class UpdateCustomOperationalTierRequestDto {
        private String name;
        private String description;
        private String referenceLevel;
        private String hierarchyPosition;
    }
}
