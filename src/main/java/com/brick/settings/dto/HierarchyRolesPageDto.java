package com.brick.settings.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HierarchyRolesPageDto {
    private String currentUserRole;
    private boolean owner;
    private boolean canManagePermissions;
    private boolean canTransferOwnership;
    private List<String> modules;
    private List<HierarchyRoleTemplateDto> roles;
    private List<ManagerScopeDto> managerScopes;
    private List<UserPermissionOverrideDto> overrides;
    private List<MemberOptionDto> members;
    private List<TargetOptionDto> departments;
    private List<TargetOptionDto> teams;
    private List<TargetOptionDto> projects;
    private List<RoleAuditLogDto> auditLogs;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MemberOptionDto {
        private UUID userId;
        private UUID employeeId;
        private String fullName;
        private String email;
        private String initials;
        private String orgRole;
        private String departmentName;
        private String jobTitle;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TargetOptionDto {
        private UUID id;
        private String name;
        private String subtitle;
    }
}
