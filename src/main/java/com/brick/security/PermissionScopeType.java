package com.brick.security;

import java.util.Locale;

/**
 * Standardized permission scopes defined in the BRICK access-level specification.
 */
public enum PermissionScopeType {
    PERSONAL,
    TEAM,
    DEPARTMENT,
    BUSINESS_UNIT,
    PROJECT,
    PLATFORM;

    public static PermissionScopeType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return BUSINESS_UNIT;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (norm) {
            case "PERSONAL", "OWN", "SELF" -> PERSONAL;
            case "TEAM" -> TEAM;
            case "DEPT", "DEPARTMENT" -> DEPARTMENT;
            case "ORG", "ORGANIZATION", "BUSINESS_UNIT", "WORKSPACE" -> BUSINESS_UNIT;
            case "PROJECT" -> PROJECT;
            case "PLATFORM" -> PLATFORM;
            default -> throw new IllegalArgumentException("Unsupported permission scope type: " + raw);
        };
    }
}
