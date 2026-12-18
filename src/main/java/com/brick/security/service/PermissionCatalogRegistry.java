package com.brick.security.service;

import lombok.Builder;
import lombok.Value;

import java.util.*;

/**
 * Central permission registry and default template catalog for BRICK's Roles & Permissions module.
 * Replaces scattered hardcoded role-name checks with explicit module/action capability definitions.
 */
public final class PermissionCatalogRegistry {

    public static final String ROLE_CODE_OWNER = "ORG_OWNER";
    public static final String ROLE_CODE_ADMIN = "ORG_ADMIN";
    public static final String ROLE_CODE_DEPARTMENT_HEAD = "DEPARTMENT_HEAD";
    public static final String ROLE_CODE_TEAM_LEAD = "TEAM_LEAD";
    public static final String ROLE_CODE_EMPLOYEE = "EMPLOYEE";

    public static final String SCOPE_PERSONAL = "PERSONAL";
    public static final String SCOPE_ASSIGNED_TEAM = "ASSIGNED_TEAM";
    public static final String SCOPE_DEPARTMENT = "DEPARTMENT";
    public static final String SCOPE_ASSIGNED_PROJECTS = "ASSIGNED_PROJECTS";
    public static final String SCOPE_ORGANIZATION = "ORGANIZATION";

    public static final Set<String> VALID_SCOPES = Set.of(
            SCOPE_PERSONAL,
            SCOPE_ASSIGNED_TEAM,
            SCOPE_DEPARTMENT,
            SCOPE_ASSIGNED_PROJECTS,
            SCOPE_ORGANIZATION
    );

    @Value
    @Builder
    public static class PermissionSpec {
        String code;
        String moduleName;
        String name;
        String description;
        String riskLevel; // LOW, MEDIUM, HIGH, CRITICAL
        String dependsOnCode;
        boolean systemPermission;
        int sortOrder;
    }

    @Value
    @Builder
    public static class SystemRoleTemplate {
        String code;
        String name;
        String description;
        int accessLevel;
        String accessScope;
        boolean isProtected;
        String colorHex;
        String iconName;
        int sortOrder;
        List<String> permissionCodes;
    }

    private static final List<PermissionSpec> ALL_PERMISSIONS = List.of(
            // Dashboard (10-19)
            spec("DASHBOARD_VIEW", "Dashboard", "View personal dashboard", "Access personal dashboard summary, My Day, deadlines, and notifications.", "LOW", null, false, 10),
            spec("DASHBOARD_ORG_SUMMARY", "Dashboard", "View organization summary", "Access organization-wide workspace overview and executive statistics.", "MEDIUM", "DASHBOARD_VIEW", false, 15),

            // Employees (20-29)
            spec("EMPLOYEE_VIEW", "Employees", "View employees", "View permitted employee profiles, directory entries, and assignments.", "LOW", null, false, 20),
            spec("EMPLOYEE_PROFILE_EDIT_SELF", "Employees", "Edit own profile", "Update personal contact details, bio, preferences, and profile photo.", "LOW", null, false, 22),
            spec("EMPLOYEE_INVITE", "Employees", "Invite employees", "Send workspace onboarding invitations to new employees.", "MEDIUM", "EMPLOYEE_VIEW", false, 24),
            spec("EMPLOYEE_EDIT", "Employees", "Edit employee records", "Modify employee job titles, reporting managers, and assignments.", "HIGH", "EMPLOYEE_VIEW", false, 26),
            spec("EMPLOYEE_DEACTIVATE", "Employees", "Activate / deactivate employees", "Suspend, deactivate, or restore employee organization access.", "HIGH", "EMPLOYEE_EDIT", true, 28),

            // Departments (30-39)
            spec("DEPARTMENT_VIEW", "Departments", "View departments", "View department structures, descriptions, and heads.", "LOW", null, false, 30),
            spec("DEPARTMENT_CREATE", "Departments", "Create departments", "Create new departments within the organization.", "HIGH", "DEPARTMENT_VIEW", false, 32),
            spec("DEPARTMENT_EDIT", "Departments", "Edit departments", "Edit department details and assign department leadership.", "HIGH", "DEPARTMENT_VIEW", false, 34),
            spec("DEPARTMENT_ARCHIVE", "Departments", "Archive departments", "Archive inactive departments while preserving audit history.", "CRITICAL", "DEPARTMENT_EDIT", true, 36),

            // Teams (40-49)
            spec("TEAM_VIEW", "Teams", "View teams", "View authorized teams, descriptions, leads, and basic roster.", "LOW", null, false, 40),
            spec("TEAM_CREATE", "Teams", "Create teams", "Create teams inside authorized departments.", "MEDIUM", "TEAM_VIEW", false, 42),
            spec("TEAM_EDIT", "Teams", "Edit team settings", "Update team details, descriptions, and permitted settings.", "MEDIUM", "TEAM_VIEW", false, 44),
            spec("TEAM_MEMBER_ASSIGN", "Teams", "Manage team members", "Add or remove members from authorized teams.", "HIGH", "TEAM_VIEW", false, 46),
            spec("TEAM_LEAD_ASSIGN", "Teams", "Assign Team Leads", "Assign or change Team Lead and Assistant Lead appointments.", "HIGH", "TEAM_VIEW", false, 48),
            spec("TEAM_ARCHIVE", "Teams", "Archive teams", "Archive inactive teams while preserving projects and membership history.", "HIGH", "TEAM_EDIT", true, 49),

            // Projects (50-59)
            spec("PROJECT_VIEW", "Projects", "View projects", "View assigned or authorized projects, milestones, and deliverables.", "LOW", null, false, 50),
            spec("PROJECT_CREATE", "Projects", "Create projects", "Create new workspace projects and assign initial teams.", "MEDIUM", "PROJECT_VIEW", false, 52),
            spec("PROJECT_EDIT", "Projects", "Edit projects", "Modify project metadata, deadlines, budgets, and project membership.", "MEDIUM", "PROJECT_VIEW", false, 54),
            spec("PROJECT_ARCHIVE", "Projects", "Archive projects", "Close or archive completed and cancelled projects.", "HIGH", "PROJECT_EDIT", false, 58),

            // Tasks (60-69)
            spec("TASK_VIEW", "Tasks", "View tasks", "View assigned tasks, project tasks, and shared team tasks.", "LOW", null, false, 60),
            spec("TASK_CREATE", "Tasks", "Create tasks", "Create tasks within authorized projects or teams.", "LOW", "TASK_VIEW", false, 62),
            spec("TASK_UPDATE", "Tasks", "Update tasks", "Update task status, progress, notes, and logged hours.", "LOW", "TASK_VIEW", false, 64),
            spec("TASK_ASSIGN", "Tasks", "Assign & prioritize tasks", "Assign or reassign tasks across team members and adjust deadlines/priority.", "MEDIUM", "TASK_VIEW", false, 66),
            spec("TASK_DELETE", "Tasks", "Delete tasks", "Permanently remove draft or duplicate tasks.", "HIGH", "TASK_UPDATE", false, 68),

            // Calendar (70-79)
            spec("CALENDAR_VIEW", "Calendar", "View calendar", "View personal, invited, and authorized team calendar events.", "LOW", null, false, 70),
            spec("CALENDAR_CREATE", "Calendar", "Create calendar events", "Schedule personal events and authorized team meetings.", "LOW", "CALENDAR_VIEW", false, 72),
            spec("CALENDAR_MANAGE_ORG", "Calendar", "Manage organization calendar", "Manage department-wide and organization-wide schedules.", "HIGH", "CALENDAR_VIEW", false, 76),

            // Inbox (80-89)
            spec("INBOX_VIEW", "Inbox", "View inbox & notifications", "Read assigned notifications, mentions, and workflow requests.", "LOW", null, false, 80),
            spec("INBOX_COLLABORATE", "Inbox", "Comment & respond", "Post comments, mentions, daily updates, and respond to requests.", "LOW", "INBOX_VIEW", false, 82),
            spec("INBOX_MANAGE_NOTIFICATIONS", "Inbox", "Configure workflow notifications", "Configure workspace notification rules and review escalations.", "HIGH", "INBOX_VIEW", false, 86),

            // Attendance (90-99)
            spec("ATTENDANCE_VIEW_OWN", "Attendance", "View own attendance", "View personal attendance logs and working hours.", "LOW", null, false, 90),
            spec("ATTENDANCE_MANAGE_TEAM", "Attendance", "Manage team attendance", "View and verify attendance summaries for authorized team/department scope.", "MEDIUM", "ATTENDANCE_VIEW_OWN", false, 94),
            spec("ATTENDANCE_APPROVE", "Attendance", "Approve attendance adjustments", "Approve or override attendance corrections within authorized scope.", "HIGH", "ATTENDANCE_MANAGE_TEAM", false, 98),

            // Leave (100-109)
            spec("LEAVE_SUBMIT", "Leave", "Submit leave requests", "Submit personal time-off and leave applications.", "LOW", null, false, 100),
            spec("LEAVE_REVIEW", "Leave", "Review & approve leave", "Approve or decline leave requests within authorized scope.", "MEDIUM", "LEAVE_SUBMIT", false, 104),

            // Reports (110-119)
            spec("REPORT_VIEW_PERSONAL", "Reports", "View personal reports", "Access personal performance metrics and tracked time summaries.", "LOW", null, false, 110),
            spec("REPORT_VIEW_TEAM", "Reports", "View team reports", "Access team delivery, workload, and overdue metrics.", "MEDIUM", "REPORT_VIEW_PERSONAL", false, 112),
            spec("REPORT_VIEW_DEPARTMENT", "Reports", "View department reports", "Access cross-team delivery and department performance analytics.", "MEDIUM", "REPORT_VIEW_TEAM", false, 114),
            spec("REPORT_VIEW_ORGANIZATION", "Reports", "View organization reports", "Access organization-wide operational and delivery analytics.", "HIGH", "REPORT_VIEW_DEPARTMENT", false, 116),

            // Documents (120-129)
            spec("DOCUMENT_VIEW", "Documents", "View documents", "View authorized shared files and project documentation.", "LOW", null, false, 120),
            spec("DOCUMENT_UPLOAD", "Documents", "Upload documents", "Upload permitted attachments and project documents.", "LOW", "DOCUMENT_VIEW", false, 122),
            spec("DOCUMENT_EDIT", "Documents", "Edit document metadata", "Organize, rename, or update shared workspace documents.", "MEDIUM", "DOCUMENT_VIEW", false, 124),
            spec("DOCUMENT_DELETE", "Documents", "Delete documents", "Remove shared documents or attachments within authorized scope.", "HIGH", "DOCUMENT_EDIT", false, 128),

            // Settings (130-139)
            spec("SETTINGS_VIEW", "Settings", "View workspace settings", "View general workspace preferences and permitted configuration.", "MEDIUM", null, false, 130),
            spec("SETTINGS_MANAGE_ORG", "Settings", "Manage organization settings", "Modify organization-wide configuration, integrations, and policies.", "CRITICAL", "SETTINGS_VIEW", true, 134),
            spec("ROLE_VIEW", "Settings", "View roles & permissions", "Inspect access levels, role definitions, and permission matrices.", "MEDIUM", null, false, 136),
            spec("ROLE_MANAGE", "Settings", "Manage roles & permissions", "Create, edit, duplicate, archive custom roles, and assign employee roles.", "CRITICAL", "ROLE_VIEW", true, 138),

            // Security (140-149)
            spec("SECURITY_LOGIN_HISTORY_OWN", "Security", "View own login activity", "Inspect personal login heatmap, timestamps, and browser/device history.", "LOW", null, false, 140),
            spec("SECURITY_AUDIT_VIEW", "Security", "View audit & security logs", "Review immutable role change history and authorized audit records.", "HIGH", null, true, 144),
            spec("SECURITY_SESSION_MANAGE", "Security", "Manage security policies & sessions", "Manage retention rules, security alerts, and protected governance actions.", "CRITICAL", "SECURITY_AUDIT_VIEW", true, 148)
    );

    private static final List<String> EMPLOYEE_PERMS = List.of(
            "DASHBOARD_VIEW",
            "EMPLOYEE_VIEW", "EMPLOYEE_PROFILE_EDIT_SELF",
            "DEPARTMENT_VIEW",
            "TEAM_VIEW",
            "PROJECT_VIEW", "PROJECT_CREATE",
            "TASK_VIEW", "TASK_CREATE", "TASK_UPDATE",
            "CALENDAR_VIEW", "CALENDAR_CREATE",
            "INBOX_VIEW", "INBOX_COLLABORATE",
            "ATTENDANCE_VIEW_OWN",
            "LEAVE_SUBMIT",
            "REPORT_VIEW_PERSONAL",
            "DOCUMENT_VIEW", "DOCUMENT_UPLOAD",
            "SECURITY_LOGIN_HISTORY_OWN"
    );

    private static final List<String> TEAM_LEAD_PERMS;
    private static final List<String> DEPT_HEAD_PERMS;
    private static final List<String> ORG_ADMIN_PERMS;
    private static final List<String> ORG_OWNER_PERMS;

    static {
        Set<String> l2 = new LinkedHashSet<>(EMPLOYEE_PERMS);
        l2.addAll(List.of(
                "TEAM_EDIT",
                "PROJECT_EDIT",
                "TASK_ASSIGN",
                "ATTENDANCE_MANAGE_TEAM",
                "LEAVE_REVIEW",
                "REPORT_VIEW_TEAM",
                "DOCUMENT_EDIT"
        ));
        TEAM_LEAD_PERMS = List.copyOf(l2);

        Set<String> l3 = new LinkedHashSet<>(l2);
        l3.addAll(List.of(
                "TEAM_CREATE", "TEAM_MEMBER_ASSIGN", "TEAM_LEAD_ASSIGN",
                "PROJECT_CREATE",
                "ATTENDANCE_APPROVE",
                "REPORT_VIEW_DEPARTMENT",
                "ROLE_VIEW"
        ));
        DEPT_HEAD_PERMS = List.copyOf(l3);

        Set<String> l4 = new LinkedHashSet<>(l3);
        l4.addAll(List.of(
                "DASHBOARD_ORG_SUMMARY",
                "EMPLOYEE_INVITE", "EMPLOYEE_EDIT", "EMPLOYEE_DEACTIVATE",
                "DEPARTMENT_CREATE", "DEPARTMENT_EDIT",
                "TEAM_ARCHIVE",
                "PROJECT_ARCHIVE", "TASK_DELETE",
                "CALENDAR_MANAGE_ORG",
                "INBOX_MANAGE_NOTIFICATIONS",
                "REPORT_VIEW_ORGANIZATION",
                "DOCUMENT_DELETE",
                "SETTINGS_VIEW", "SETTINGS_MANAGE_ORG", "ROLE_MANAGE",
                "SECURITY_AUDIT_VIEW"
        ));
        ORG_ADMIN_PERMS = List.copyOf(l4);

        Set<String> l5 = new LinkedHashSet<>();
        for (PermissionSpec spec : ALL_PERMISSIONS) {
            l5.add(spec.getCode());
        }
        ORG_OWNER_PERMS = List.copyOf(l5);
    }

    private static final List<SystemRoleTemplate> STANDARD_TEMPLATES = List.of(
            SystemRoleTemplate.builder()
                    .code(ROLE_CODE_OWNER)
                    .name("Organization Owner")
                    .description("Owns the organization and controls organization-wide configuration, users, roles, permissions, security policies, and business governance.")
                    .accessLevel(5)
                    .accessScope(SCOPE_ORGANIZATION)
                    .isProtected(true)
                    .colorHex("#DDF247")
                    .iconName("crown")
                    .sortOrder(1)
                    .permissionCodes(ORG_OWNER_PERMS)
                    .build(),
            SystemRoleTemplate.builder()
                    .code(ROLE_CODE_ADMIN)
                    .name("Organization Admin")
                    .description("Manages organization operations, employees, departments, teams, projects, custom roles, and delegated workspace settings.")
                    .accessLevel(4)
                    .accessScope(SCOPE_ORGANIZATION)
                    .isProtected(true)
                    .colorHex("#3B82F6")
                    .iconName("shield-check")
                    .sortOrder(2)
                    .permissionCodes(ORG_ADMIN_PERMS)
                    .build(),
            SystemRoleTemplate.builder()
                    .code(ROLE_CODE_DEPARTMENT_HEAD)
                    .name("Department Head")
                    .description("Manages one or more assigned departments, their teams, leadership appointments, department delivery reports, and operations.")
                    .accessLevel(3)
                    .accessScope(SCOPE_DEPARTMENT)
                    .isProtected(true)
                    .colorHex("#8B5CF6")
                    .iconName("building")
                    .sortOrder(3)
                    .permissionCodes(DEPT_HEAD_PERMS)
                    .build(),
            SystemRoleTemplate.builder()
                    .code(ROLE_CODE_TEAM_LEAD)
                    .name("Team Lead")
                    .description("Manages assigned teams, team tasks, project delivery, workload coordination, leave/attendance review, and team reporting.")
                    .accessLevel(2)
                    .accessScope(SCOPE_ASSIGNED_TEAM)
                    .isProtected(true)
                    .colorHex("#10B981")
                    .iconName("users")
                    .sortOrder(4)
                    .permissionCodes(TEAM_LEAD_PERMS)
                    .build(),
            SystemRoleTemplate.builder()
                    .code(ROLE_CODE_EMPLOYEE)
                    .name("Employee")
                    .description("Performs assigned project and task work, tracks time, views personal login activity, and collaborates within permitted teams.")
                    .accessLevel(1)
                    .accessScope(SCOPE_PERSONAL)
                    .isProtected(true)
                    .colorHex("#64748B")
                    .iconName("user")
                    .sortOrder(5)
                    .permissionCodes(EMPLOYEE_PERMS)
                    .build()
    );

    private PermissionCatalogRegistry() {
    }

    private static PermissionSpec spec(
            String code,
            String moduleName,
            String name,
            String description,
            String riskLevel,
            String dependsOnCode,
            boolean systemPermission,
            int sortOrder) {
        return PermissionSpec.builder()
                .code(code)
                .moduleName(moduleName)
                .name(name)
                .description(description)
                .riskLevel(riskLevel)
                .dependsOnCode(dependsOnCode)
                .systemPermission(systemPermission)
                .sortOrder(sortOrder)
                .build();
    }

    public static List<PermissionSpec> getAllPermissions() {
        return ALL_PERMISSIONS;
    }

    public static List<SystemRoleTemplate> getStandardTemplates() {
        return STANDARD_TEMPLATES;
    }

    public static Optional<PermissionSpec> findPermission(String code) {
        if (code == null) return Optional.empty();
        String norm = code.trim().toUpperCase(Locale.ROOT);
        return ALL_PERMISSIONS.stream().filter(p -> p.getCode().equals(norm)).findFirst();
    }
}
