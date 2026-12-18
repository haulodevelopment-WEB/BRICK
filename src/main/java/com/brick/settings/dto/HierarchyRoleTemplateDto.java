package com.brick.settings.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HierarchyRoleTemplateDto {
    private String roleCode;
    private String roleName;
    private String roleCategory;
    private String description;
    private int memberCount;
    private boolean editable;
    private Map<String, Map<String, Boolean>> modulePermissions;
}
