package com.brick.security;

import com.brick.organization.entity.Organization;
import com.brick.settings.entity.RolePermission;
import com.brick.settings.entity.RolePermissionCategory;
import com.brick.settings.repository.RolePermissionRepository;

import java.util.*;

/**
 * Canonical module constants, 4-category role templates, and default permission matrix
 * matching BRICK's organizational hierarchy (Owner, Admin, Manager, Dept Head, Team Lead, Employee)
 * alongside separate Department, Team, and Project roles.
 */
public final class HierarchyRoleTemplateCatalog {

    public static final String MODULE_ORGANIZATION = "Organization";
    public static final String MODULE_DEPARTMENTS = "Departments";
    public static final String MODULE_TEAMS = "Teams";
    public static final String MODULE_EMPLOYEES = "Employees";
    public static final String MODULE_PROJECTS = "Projects";
    public static final String MODULE_TASKS = "Tasks";
    public static final String MODULE_CALENDAR = "Calendar";
    public static final String MODULE_ATTENDANCE = "Attendance";
    public static final String MODULE_LEAVE = "Leave";
    public static final String MODULE_INSIGHTS = "Insights";
    public static final String MODULE_REPORTS = "Reports";
    public static final String MODULE_PERMISSIONS = "Permissions";
    public static final String MODULE_SETTINGS = "Settings";
    public static final String MODULE_DOCUMENTS = "Documents";

    public static final List<String> ALL_MODULES = List.of(
            MODULE_ORGANIZATION,
            MODULE_DEPARTMENTS,
            MODULE_TEAMS,
            MODULE_EMPLOYEES,
            MODULE_PROJECTS,
            MODULE_TASKS,
            MODULE_CALENDAR,
            MODULE_ATTENDANCE,
            MODULE_LEAVE,
            MODULE_INSIGHTS,
            MODULE_REPORTS,
            MODULE_PERMISSIONS,
            MODULE_SETTINGS,
            MODULE_DOCUMENTS
    );

    public static final String ROLE_OWNER = "role-owner";
    public static final String ROLE_ADMIN = "role-admin";
    public static final String ROLE_MANAGER = "role-manager";
    public static final String ROLE_MEMBER = "role-member";

    public static final String ROLE_DEPT_HEAD = "role-dept-head";
    public static final String ROLE_DEPT_ASST = "role-dept-asst";
    public static final String ROLE_DEPT_MEMBER = "role-dept-member";

    public static final String ROLE_TEAM_LEAD = "role-team-lead";
    public static final String ROLE_TEAM_ASST = "role-team-asst";
    public static final String ROLE_TEAM_MEMBER = "role-team-member";

    public static final String ROLE_PROJ_OWNER = "role-proj-owner";
    public static final String ROLE_PROJ_MANAGER = "role-proj-manager";
    public static final String ROLE_PROJ_CONTRIBUTOR = "role-proj-contributor";
    public static final String ROLE_PROJ_VIEWER = "role-proj-viewer";

    public record RoleTemplateSpec(
            RolePermissionCategory category,
            String roleCode,
            String roleName,
            String description,
            int sortOrder,
            Map<String, boolean[]> defaults
    ) {}

    private static final List<RoleTemplateSpec> SPECS = buildSpecs();
    private static final Map<String, RoleTemplateSpec> SPEC_BY_CODE = indexSpecs();

    private HierarchyRoleTemplateCatalog() {}

    public static List<RoleTemplateSpec> allSpecs() {
        return SPECS;
    }

    public static Optional<RoleTemplateSpec> findSpec(String roleCode) {
        if (roleCode == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(SPEC_BY_CODE.get(roleCode.trim().toLowerCase(Locale.ROOT)));
    }

    public static String normalizeModuleName(String raw) {
        if (raw == null || raw.isBlank()) {
            return MODULE_PROJECTS;
        }
        String clean = raw.trim();
        if ("Team".equalsIgnoreCase(clean)) {
            return MODULE_TEAMS;
        }
        for (String mod : ALL_MODULES) {
            if (mod.equalsIgnoreCase(clean)) {
                return mod;
            }
        }
        return clean;
    }

    public static boolean defaultActionAllowed(String roleCode, String moduleName, String action) {
        RoleTemplateSpec spec = SPEC_BY_CODE.get(roleCode != null ? roleCode.toLowerCase(Locale.ROOT) : ROLE_MEMBER);
        if (spec == null) {
            return false;
        }
        String canonicalMod = normalizeModuleName(moduleName);
        boolean[] flags = spec.defaults().get(canonicalMod);
        if (flags == null) {
            return false;
        }
        return switch (action != null ? action.toUpperCase(Locale.ROOT) : "") {
            case OrganizationAccessService.ACTION_VIEW -> flags[0];
            case OrganizationAccessService.ACTION_CREATE -> flags[1];
            case OrganizationAccessService.ACTION_EDIT -> flags[2];
            case OrganizationAccessService.ACTION_DELETE -> flags[3];
            default -> false;
        };
    }

    public static void ensureSeeded(Organization org, RolePermissionRepository repository) {
        if (org == null || org.getId() == null) {
            return;
        }
        List<RolePermission> existing = repository
                .findByOrganizationIdOrderBySortOrderAscRoleCodeAscModuleNameAsc(org.getId());
        Set<String> existingKeys = new HashSet<>();
        for (RolePermission row : existing) {
            existingKeys.add(row.getRoleCode().toLowerCase(Locale.ROOT) + "|" + row.getModuleName().toLowerCase(Locale.ROOT));
        }

        List<RolePermission> toInsert = new ArrayList<>();
        for (RoleTemplateSpec spec : SPECS) {
            for (String mod : ALL_MODULES) {
                String key = spec.roleCode().toLowerCase(Locale.ROOT) + "|" + mod.toLowerCase(Locale.ROOT);
                if (existingKeys.contains(key)) {
                    continue;
                }
                boolean[] flags = spec.defaults().getOrDefault(mod, new boolean[]{false, false, false, false});
                toInsert.add(RolePermission.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .roleCategory(spec.category())
                        .roleCode(spec.roleCode())
                        .roleName(spec.roleName())
                        .roleDescription(spec.description())
                        .moduleName(mod)
                        .canView(flags[0])
                        .canCreate(flags[1])
                        .canEdit(flags[2])
                        .canDelete(flags[3])
                        .sortOrder(spec.sortOrder())
                        .build());
            }
        }
        if (!toInsert.isEmpty()) {
            repository.saveAll(toInsert);
        }
    }

    private static Map<String, RoleTemplateSpec> indexSpecs() {
        Map<String, RoleTemplateSpec> map = new LinkedHashMap<>();
        for (RoleTemplateSpec spec : SPECS) {
            map.put(spec.roleCode().toLowerCase(Locale.ROOT), spec);
        }
        return Collections.unmodifiableMap(map);
    }

    private static boolean[] f(boolean v, boolean c, boolean e, boolean d) {
        return new boolean[]{v, c, e, d};
    }

    private static Map<String, boolean[]> fullMatrix() {
        Map<String, boolean[]> m = new LinkedHashMap<>();
        for (String mod : ALL_MODULES) {
            m.put(mod, f(true, true, true, true));
        }
        return m;
    }

    private static List<RoleTemplateSpec> buildSpecs() {
        List<RoleTemplateSpec> list = new ArrayList<>();

        // --- ORGANIZATION ROLES ---
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.ORGANIZATION, ROLE_OWNER, "Organization Owner",
                "Highest authority with complete organization control, billing, and ownership transfer.",
                1, fullMatrix()));

        Map<String, boolean[]> adminMap = new LinkedHashMap<>();
        adminMap.put(MODULE_ORGANIZATION, f(true, false, true, false));
        adminMap.put(MODULE_DEPARTMENTS, f(true, true, true, true));
        adminMap.put(MODULE_TEAMS, f(true, true, true, true));
        adminMap.put(MODULE_EMPLOYEES, f(true, true, true, true));
        adminMap.put(MODULE_PROJECTS, f(true, true, true, true));
        adminMap.put(MODULE_TASKS, f(true, true, true, true));
        adminMap.put(MODULE_CALENDAR, f(true, true, true, true));
        adminMap.put(MODULE_ATTENDANCE, f(true, false, true, false));
        adminMap.put(MODULE_LEAVE, f(true, true, true, false));
        adminMap.put(MODULE_INSIGHTS, f(true, false, false, false));
        adminMap.put(MODULE_REPORTS, f(true, true, false, false));
        adminMap.put(MODULE_PERMISSIONS, f(true, false, true, false));
        adminMap.put(MODULE_SETTINGS, f(true, true, true, false));
        adminMap.put(MODULE_DOCUMENTS, f(true, true, true, true));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.ORGANIZATION, ROLE_ADMIN, "Organization Admin",
                "Delegated administrative authority across authorized departments, employees, projects, and settings.",
                2, Collections.unmodifiableMap(adminMap)));

        Map<String, boolean[]> mgrMap = new LinkedHashMap<>();
        mgrMap.put(MODULE_ORGANIZATION, f(false, false, false, false));
        mgrMap.put(MODULE_DEPARTMENTS, f(true, false, false, false));
        mgrMap.put(MODULE_TEAMS, f(true, false, true, false));
        mgrMap.put(MODULE_EMPLOYEES, f(true, false, false, false));
        mgrMap.put(MODULE_PROJECTS, f(true, true, true, false));
        mgrMap.put(MODULE_TASKS, f(true, true, true, false));
        mgrMap.put(MODULE_CALENDAR, f(true, true, true, false));
        mgrMap.put(MODULE_ATTENDANCE, f(true, false, false, false));
        mgrMap.put(MODULE_LEAVE, f(true, false, false, false));
        mgrMap.put(MODULE_INSIGHTS, f(true, false, false, false));
        mgrMap.put(MODULE_REPORTS, f(true, true, false, false));
        mgrMap.put(MODULE_PERMISSIONS, f(false, false, false, false));
        mgrMap.put(MODULE_SETTINGS, f(false, false, false, false));
        mgrMap.put(MODULE_DOCUMENTS, f(true, true, true, false));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.ORGANIZATION, ROLE_MANAGER, "Organization Manager",
                "Operational authority limited strictly to assigned organization, department, team, or project scopes.",
                3, Collections.unmodifiableMap(mgrMap)));

        Map<String, boolean[]> memberMap = new LinkedHashMap<>();
        memberMap.put(MODULE_ORGANIZATION, f(false, false, false, false));
        memberMap.put(MODULE_DEPARTMENTS, f(true, false, false, false));
        memberMap.put(MODULE_TEAMS, f(true, false, false, false));
        memberMap.put(MODULE_EMPLOYEES, f(true, false, false, false));
        memberMap.put(MODULE_PROJECTS, f(true, true, false, false));
        memberMap.put(MODULE_TASKS, f(true, true, true, false));
        memberMap.put(MODULE_CALENDAR, f(true, true, true, false));
        memberMap.put(MODULE_ATTENDANCE, f(true, true, false, false));
        memberMap.put(MODULE_LEAVE, f(true, true, false, false));
        memberMap.put(MODULE_INSIGHTS, f(true, false, false, false));
        memberMap.put(MODULE_REPORTS, f(true, false, false, false));
        memberMap.put(MODULE_PERMISSIONS, f(false, false, false, false));
        memberMap.put(MODULE_SETTINGS, f(false, false, false, false));
        memberMap.put(MODULE_DOCUMENTS, f(true, true, true, false));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.ORGANIZATION, ROLE_MEMBER, "Employee / Member",
                "Standard employee with access limited to own profile, team, teammates, and assigned projects/tasks.",
                4, Collections.unmodifiableMap(memberMap)));

        // --- DEPARTMENT ROLES ---
        Map<String, boolean[]> deptHeadMap = new LinkedHashMap<>();
        deptHeadMap.put(MODULE_ORGANIZATION, f(true, false, false, false));
        deptHeadMap.put(MODULE_DEPARTMENTS, f(true, false, true, false));
        deptHeadMap.put(MODULE_TEAMS, f(true, true, true, true));
        deptHeadMap.put(MODULE_EMPLOYEES, f(true, false, true, false));
        deptHeadMap.put(MODULE_PROJECTS, f(true, true, true, false));
        deptHeadMap.put(MODULE_TASKS, f(true, true, true, false));
        deptHeadMap.put(MODULE_CALENDAR, f(true, true, true, true));
        deptHeadMap.put(MODULE_ATTENDANCE, f(true, false, false, false));
        deptHeadMap.put(MODULE_LEAVE, f(true, false, true, false));
        deptHeadMap.put(MODULE_INSIGHTS, f(true, false, false, false));
        deptHeadMap.put(MODULE_REPORTS, f(true, true, false, false));
        deptHeadMap.put(MODULE_PERMISSIONS, f(false, false, false, false));
        deptHeadMap.put(MODULE_SETTINGS, f(false, false, false, false));
        deptHeadMap.put(MODULE_DOCUMENTS, f(true, true, true, true));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.DEPARTMENT, ROLE_DEPT_HEAD, "Department Head",
                "Manages their assigned department, department teams, and department workload without org Admin control.",
                10, Collections.unmodifiableMap(deptHeadMap)));

        Map<String, boolean[]> deptAsstMap = new LinkedHashMap<>();
        deptAsstMap.put(MODULE_ORGANIZATION, f(true, false, false, false));
        deptAsstMap.put(MODULE_DEPARTMENTS, f(true, false, true, false));
        deptAsstMap.put(MODULE_TEAMS, f(true, true, true, false));
        deptAsstMap.put(MODULE_EMPLOYEES, f(true, false, true, false));
        deptAsstMap.put(MODULE_PROJECTS, f(true, true, true, false));
        deptAsstMap.put(MODULE_TASKS, f(true, true, true, false));
        deptAsstMap.put(MODULE_CALENDAR, f(true, true, true, false));
        deptAsstMap.put(MODULE_ATTENDANCE, f(true, false, false, false));
        deptAsstMap.put(MODULE_LEAVE, f(true, false, false, false));
        deptAsstMap.put(MODULE_INSIGHTS, f(true, false, false, false));
        deptAsstMap.put(MODULE_REPORTS, f(true, false, false, false));
        deptAsstMap.put(MODULE_PERMISSIONS, f(false, false, false, false));
        deptAsstMap.put(MODULE_SETTINGS, f(false, false, false, false));
        deptAsstMap.put(MODULE_DOCUMENTS, f(true, true, true, false));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.DEPARTMENT, ROLE_DEPT_ASST, "Assistant Department Head",
                "Assists the Department Head in coordinating teams and work inside their department.",
                11, Collections.unmodifiableMap(deptAsstMap)));

        list.add(new RoleTemplateSpec(
                RolePermissionCategory.DEPARTMENT, ROLE_DEPT_MEMBER, "Department Member",
                "Standard department participant with read access to basic department information.",
                12, Collections.unmodifiableMap(memberMap)));

        // --- TEAM ROLES ---
        Map<String, boolean[]> teamLeadMap = new LinkedHashMap<>();
        teamLeadMap.put(MODULE_ORGANIZATION, f(false, false, false, false));
        teamLeadMap.put(MODULE_DEPARTMENTS, f(true, false, false, false));
        teamLeadMap.put(MODULE_TEAMS, f(true, false, true, false));
        teamLeadMap.put(MODULE_EMPLOYEES, f(true, false, false, false));
        teamLeadMap.put(MODULE_PROJECTS, f(true, true, true, false));
        teamLeadMap.put(MODULE_TASKS, f(true, true, true, false));
        teamLeadMap.put(MODULE_CALENDAR, f(true, true, true, true));
        teamLeadMap.put(MODULE_ATTENDANCE, f(false, false, false, false));
        teamLeadMap.put(MODULE_LEAVE, f(false, false, false, false));
        teamLeadMap.put(MODULE_INSIGHTS, f(true, false, false, false));
        teamLeadMap.put(MODULE_REPORTS, f(true, false, false, false));
        teamLeadMap.put(MODULE_PERMISSIONS, f(false, false, false, false));
        teamLeadMap.put(MODULE_SETTINGS, f(false, false, false, false));
        teamLeadMap.put(MODULE_DOCUMENTS, f(true, true, true, true));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.TEAM, ROLE_TEAM_LEAD, "Team Lead",
                "Manages a specific team, assigns tasks to members, reviews work, and views team insights.",
                20, Collections.unmodifiableMap(teamLeadMap)));

        Map<String, boolean[]> teamAsstMap = new LinkedHashMap<>();
        teamAsstMap.put(MODULE_ORGANIZATION, f(false, false, false, false));
        teamAsstMap.put(MODULE_DEPARTMENTS, f(true, false, false, false));
        teamAsstMap.put(MODULE_TEAMS, f(true, false, true, false));
        teamAsstMap.put(MODULE_EMPLOYEES, f(true, false, false, false));
        teamAsstMap.put(MODULE_PROJECTS, f(true, false, true, false));
        teamAsstMap.put(MODULE_TASKS, f(true, true, true, false));
        teamAsstMap.put(MODULE_CALENDAR, f(true, true, true, false));
        teamAsstMap.put(MODULE_ATTENDANCE, f(false, false, false, false));
        teamAsstMap.put(MODULE_LEAVE, f(false, false, false, false));
        teamAsstMap.put(MODULE_INSIGHTS, f(true, false, false, false));
        teamAsstMap.put(MODULE_REPORTS, f(true, false, false, false));
        teamAsstMap.put(MODULE_PERMISSIONS, f(false, false, false, false));
        teamAsstMap.put(MODULE_SETTINGS, f(false, false, false, false));
        teamAsstMap.put(MODULE_DOCUMENTS, f(true, true, true, false));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.TEAM, ROLE_TEAM_ASST, "Assistant Team Lead",
                "Supports the Team Lead with task coordination and team scheduling.",
                21, Collections.unmodifiableMap(teamAsstMap)));

        list.add(new RoleTemplateSpec(
                RolePermissionCategory.TEAM, ROLE_TEAM_MEMBER, "Team Member",
                "Contributes to team tasks, discussions, and meetings.",
                22, Collections.unmodifiableMap(memberMap)));

        // --- PROJECT ROLES ---
        Map<String, boolean[]> projOwnerMap = new LinkedHashMap<>();
        projOwnerMap.put(MODULE_PROJECTS, f(true, true, true, true));
        projOwnerMap.put(MODULE_TASKS, f(true, true, true, true));
        projOwnerMap.put(MODULE_DOCUMENTS, f(true, true, true, true));
        projOwnerMap.put(MODULE_CALENDAR, f(true, true, true, false));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.PROJECT, ROLE_PROJ_OWNER, "Project Owner",
                "Owns project direction, membership, milestones, and deliverables within that project only.",
                30, Collections.unmodifiableMap(projOwnerMap)));

        Map<String, boolean[]> projMgrMap = new LinkedHashMap<>();
        projMgrMap.put(MODULE_PROJECTS, f(true, true, true, false));
        projMgrMap.put(MODULE_TASKS, f(true, true, true, true));
        projMgrMap.put(MODULE_DOCUMENTS, f(true, true, true, false));
        projMgrMap.put(MODULE_CALENDAR, f(true, true, true, false));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.PROJECT, ROLE_PROJ_MANAGER, "Project Manager",
                "Manages tasks, timelines, and specifications for assigned projects.",
                31, Collections.unmodifiableMap(projMgrMap)));

        Map<String, boolean[]> projContribMap = new LinkedHashMap<>();
        projContribMap.put(MODULE_PROJECTS, f(true, false, false, false));
        projContribMap.put(MODULE_TASKS, f(true, true, true, false));
        projContribMap.put(MODULE_DOCUMENTS, f(true, true, true, false));
        projContribMap.put(MODULE_CALENDAR, f(true, false, false, false));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.PROJECT, ROLE_PROJ_CONTRIBUTOR, "Contributor",
                "Executes assigned project tasks and contributes project documents.",
                32, Collections.unmodifiableMap(projContribMap)));

        Map<String, boolean[]> projViewerMap = new LinkedHashMap<>();
        projViewerMap.put(MODULE_PROJECTS, f(true, false, false, false));
        projViewerMap.put(MODULE_TASKS, f(true, false, false, false));
        projViewerMap.put(MODULE_DOCUMENTS, f(true, false, false, false));
        projViewerMap.put(MODULE_CALENDAR, f(true, false, false, false));
        list.add(new RoleTemplateSpec(
                RolePermissionCategory.PROJECT, ROLE_PROJ_VIEWER, "Viewer",
                "Read-only access to explicitly shared project deliverables.",
                33, Collections.unmodifiableMap(projViewerMap)));

        return Collections.unmodifiableList(list);
    }
}
