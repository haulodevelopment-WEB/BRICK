package com.brick.security;

import java.util.Locale;
import java.util.Set;

/**
 * Standardized action codes for role permissions, scoped overrides, and central permission evaluation.
 */
public final class PermissionActionCode {

    private PermissionActionCode() {
    }

    public static final String VIEW = "VIEW";
    public static final String CREATE = "CREATE";
    public static final String EDIT = "EDIT";
    public static final String DELETE = "DELETE";
    public static final String ARCHIVE = "ARCHIVE";
    public static final String ASSIGN = "ASSIGN";
    public static final String APPROVE = "APPROVE";
    public static final String REJECT = "REJECT";
    public static final String MANAGE_MEMBERS = "MANAGE_MEMBERS";
    public static final String MANAGE_LEADERSHIP = "MANAGE_LEADERSHIP";
    public static final String MANAGE_SETTINGS = "MANAGE_SETTINGS";
    public static final String EXPORT = "EXPORT";
    public static final String MANAGE_PERMISSIONS = "MANAGE_PERMISSIONS";

    public static final Set<String> ALL_ACTIONS = Set.of(
            VIEW,
            CREATE,
            EDIT,
            DELETE,
            ARCHIVE,
            ASSIGN,
            APPROVE,
            REJECT,
            MANAGE_MEMBERS,
            MANAGE_LEADERSHIP,
            MANAGE_SETTINGS,
            EXPORT,
            MANAGE_PERMISSIONS
    );

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Permission action code is required");
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (!ALL_ACTIONS.contains(norm)) {
            throw new IllegalArgumentException("Unsupported permission action code: " + raw);
        }
        return norm;
    }

    /**
     * Maps fine-grained action codes to the closest base CRUD column when checking module-level matrix rows.
     */
    public static String toBaseCrudAction(String actionCode) {
        String norm = normalize(actionCode);
        return switch (norm) {
            case VIEW, EXPORT -> VIEW;
            case CREATE -> CREATE;
            case DELETE -> DELETE;
            case EDIT, ARCHIVE, ASSIGN, APPROVE, REJECT,
                 MANAGE_MEMBERS, MANAGE_LEADERSHIP, MANAGE_SETTINGS, MANAGE_PERMISSIONS -> EDIT;
            default -> VIEW;
        };
    }
}
