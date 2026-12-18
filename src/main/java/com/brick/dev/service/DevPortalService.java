package com.brick.dev.service;

import com.brick.auth.dto.AuthResponse;
import com.brick.auth.dto.UserProfileDto;
import com.brick.common.exception.BadRequestException;
import com.brick.dev.dto.ColumnMetadataDto;
import com.brick.dev.dto.DevOverviewDto;
import com.brick.dev.dto.DevUserDto;
import com.brick.dev.dto.TableDataDto;
import com.brick.dev.dto.TableMetadataDto;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.service.ProfileSecurityService;
import com.brick.security.CustomUserDetails;
import com.brick.security.CustomUserDetailsService;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@Profile({"dev", "local", "test"})
@RequiredArgsConstructor
public class DevPortalService {

    private static final String UNKNOWN_BCRYPT_NOTE = "BCrypt protected (set a dev password below to display)";

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final UserRepository userRepository;
    private final CustomUserDetailsService customUserDetailsService;
    private final SecurityContextRepository securityContextRepository;
    private final PasswordEncoder passwordEncoder;
    private final OrganizationRepository organizationRepository;
    private final ProfileSecurityService profileSecurityService;

    // Volatile dev-only cache keyed by passwordHash so real DB storage remains strictly BCrypt-hashed.
    private final Map<String, Optional<String>> knownPasswordByHash = new ConcurrentHashMap<>();

    public List<String> getPublicTableNames() {
        String sql = "SELECT table_name FROM information_schema.tables " +
                     "WHERE LOWER(table_schema) = 'public' AND table_type = 'BASE TABLE' " +
                     "ORDER BY table_name ASC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> rs.getString("table_name"));
    }

    public List<TableMetadataDto> getAllTablesWithColumns() {
        List<String> tableNames = getPublicTableNames();
        List<TableMetadataDto> result = new ArrayList<>();

        for (String tableName : tableNames) {
            long rowCount = 0;
            try {
                // Safely query count using verified table name from schema
                Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM \"" + tableName + "\"", Long.class);
                if (count != null) rowCount = count;
            } catch (Exception e) {
                log.warn("Could not count rows for table {}", tableName, e);
            }

            List<ColumnMetadataDto> columns = getColumnsForTable(tableName);
            result.add(TableMetadataDto.builder()
                    .tableName(tableName)
                    .rowCount(rowCount)
                    .columns(columns)
                    .build());
        }

        return result;
    }

    public List<ColumnMetadataDto> getColumnsForTable(String tableName) {
        Set<String> primaryKeys = new HashSet<>();
        Map<String, String> foreignKeys = new HashMap<>();

        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            String schema = conn.getSchema();
            if (schema == null) schema = "public";

            // 1. Primary Keys
            try (ResultSet pkRs = metaData.getPrimaryKeys(null, schema, tableName)) {
                while (pkRs.next()) {
                    primaryKeys.add(pkRs.getString("COLUMN_NAME").toLowerCase());
                }
            } catch (Exception e) {
                log.debug("Primary key lookup skipped for table {}", tableName);
            }

            // 2. Foreign Keys
            try (ResultSet fkRs = metaData.getImportedKeys(null, schema, tableName)) {
                while (fkRs.next()) {
                    String fkColumn = fkRs.getString("FKCOLUMN_NAME").toLowerCase();
                    String pkTable = fkRs.getString("PKTABLE_NAME");
                    String pkColumn = fkRs.getString("PKCOLUMN_NAME");
                    foreignKeys.put(fkColumn, pkTable + "(" + pkColumn + ")");
                }
            } catch (Exception e) {
                log.debug("Foreign key lookup skipped for table {}", tableName);
            }
        } catch (Exception e) {
            log.warn("Could not retrieve JDBC metadata for table {}", tableName, e);
        }

        String sql = "SELECT column_name, data_type, character_maximum_length, is_nullable, column_default, ordinal_position " +
                     "FROM information_schema.columns " +
                     "WHERE LOWER(table_schema) = 'public' AND LOWER(table_name) = LOWER(?) " +
                     "ORDER BY ordinal_position ASC";

        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            String colName = rs.getString("column_name");
            String lowerCol = colName.toLowerCase();
            String dataType = rs.getString("data_type").toUpperCase();
            int charLen = rs.getInt("character_maximum_length");
            if (!rs.wasNull() && charLen > 0) {
                dataType = dataType + "(" + charLen + ")";
            }

            boolean isNullable = "YES".equalsIgnoreCase(rs.getString("is_nullable"));
            String defaultValue = rs.getString("column_default");
            int position = rs.getInt("ordinal_position");

            boolean isPk = primaryKeys.contains(lowerCol);
            String fkTarget = foreignKeys.get(lowerCol);

            return ColumnMetadataDto.builder()
                    .columnName(colName)
                    .dataType(dataType)
                    .nullable(isNullable)
                    .defaultValue(defaultValue)
                    .ordinalPosition(position)
                    .primaryKey(isPk)
                    .foreignKeyTarget(fkTarget)
                    .uniqueConstraint(null)
                    .build();
        }, tableName);
    }

    public TableDataDto getTableData(String tableName, int limit) {
        List<String> validTables = getPublicTableNames();
        String matchedTable = validTables.stream()
                .filter(t -> t.equalsIgnoreCase(tableName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Table '" + tableName + "' not found in public database schema"));

        int maxLimit = Math.min(Math.max(limit, 1), 100);

        long totalRows = 0;
        try {
            Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM \"" + matchedTable + "\"", Long.class);
            if (count != null) totalRows = count;
        } catch (Exception e) {
            log.warn("Could not count table rows", e);
        }

        List<String> columnNames = new ArrayList<>();
        List<Map<String, Object>> rows = new ArrayList<>();

        jdbcTemplate.query("SELECT * FROM \"" + matchedTable + "\" LIMIT " + maxLimit, rs -> {
            int colCount = rs.getMetaData().getColumnCount();
            if (columnNames.isEmpty()) {
                for (int i = 1; i <= colCount; i++) {
                    columnNames.add(rs.getMetaData().getColumnName(i));
                }
            }

            Map<String, Object> rowMap = new LinkedHashMap<>();
            for (int i = 1; i <= colCount; i++) {
                String col = rs.getMetaData().getColumnName(i);
                Object val = rs.getObject(i);
                rowMap.put(col, val != null ? val.toString() : null);
            }
            rows.add(rowMap);
        });

        Map<String, String> resolved = buildResolvedReferences();

        return TableDataDto.builder()
                .tableName(matchedTable)
                .totalRows(totalRows)
                .columnNames(columnNames)
                .rows(rows)
                .resolvedReferences(resolved)
                .build();
    }

    private Map<String, String> buildResolvedReferences() {
        Map<String, String> map = new HashMap<>();

        // 1. Organizations: id -> name
        try {
            jdbcTemplate.query("SELECT id, name FROM organizations", rs -> {
                String id = rs.getString("id");
                String name = rs.getString("name");
                if (id != null && name != null) {
                    map.put(id, "🏢 " + name);
                }
            });
        } catch (Exception e) {
            log.debug("Could not resolve organizations for dev portal", e);
        }

        // 2. Users: id -> full_name (email)
        try {
            jdbcTemplate.query("SELECT id, full_name, email FROM users", rs -> {
                String id = rs.getString("id");
                String fullName = rs.getString("full_name");
                String email = rs.getString("email");

                if (id != null) {
                    String label = "👤 " + (fullName != null ? fullName : "User");
                    if (email != null) label += " (" + email + ")";
                    map.put(id, label);
                }
            });
        } catch (Exception e) {
            log.debug("Could not resolve users for dev portal", e);
        }

        // 3. Projects: id -> name
        try {
            jdbcTemplate.query("SELECT id, name FROM projects", rs -> {
                String id = rs.getString("id");
                String name = rs.getString("name");
                if (id != null && name != null) {
                    map.put(id, "📁 " + name);
                }
            });
        } catch (Exception e) {
            log.debug("Could not resolve projects for dev portal", e);
        }

        // 4. Tasks: id -> title
        try {
            jdbcTemplate.query("SELECT id, title FROM tasks", rs -> {
                String id = rs.getString("id");
                String title = rs.getString("title");
                if (id != null && title != null) {
                    map.put(id, "📋 " + title);
                }
            });
        } catch (Exception e) {
            log.debug("Could not resolve tasks for dev portal", e);
        }

        return map;
    }

    private static final String DEV_USER_SELECT =
            "SELECT u.id, u.full_name, u.email, u.status, u.password_hash, u.created_at, u.updated_at, u.last_login_at, " +
            "up.last_password_changed_at, m.role, o.name AS org_name, o.id AS org_id " +
            "FROM users u " +
            "LEFT JOIN user_profiles up ON u.id = up.user_id " +
            "LEFT JOIN organization_memberships m ON u.id = m.user_id " +
            "LEFT JOIN organizations o ON m.organization_id = o.id ";

    public List<DevUserDto> getDevUsers() {
        String sql = DEV_USER_SELECT + "ORDER BY u.created_at ASC";
        int[] remainingProbes = { 60 };
        Map<UUID, UserHierarchySnapshot> hierarchyMap = loadUserHierarchyMap();
        return jdbcTemplate.query(sql, (rs, rowNum) -> mapDevUserRow(rs, remainingProbes, hierarchyMap));
    }

    /**
     * Updates a user's BCrypt password hash in local/dev profiles and remembers the plaintext
     * in memory for display/copy inside the Developer Portal without persisting plaintext to DB.
     */
    @Transactional
    public DevUserDto setDevUserPassword(UUID userId, String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank() || rawPassword.length() < 6 || rawPassword.length() > 128) {
            throw new BadRequestException("Password must be between 6 and 128 characters.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadRequestException("User not found with id: " + userId));

        String encoded = passwordEncoder.encode(rawPassword);
        user.setPasswordHash(encoded);
        userRepository.saveAndFlush(user);
        jdbcTemplate.update(
                "UPDATE user_profiles SET last_password_changed_at = CURRENT_TIMESTAMP WHERE user_id = ?",
                userId);
        knownPasswordByHash.put(encoded, Optional.of(rawPassword));

        Map<UUID, UserHierarchySnapshot> hierarchyMap = loadUserHierarchyMap();
        String sql = DEV_USER_SELECT + "WHERE u.id = ? LIMIT 1";
        List<DevUserDto> updated = jdbcTemplate.query(sql, (rs, rowNum) -> mapDevUserRow(rs, new int[]{ 0 }, hierarchyMap), userId);
        return updated.isEmpty() ? DevUserDto.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .status(user.getStatus() != null ? user.getStatus().name() : "ACTIVE")
                .passwordKnown(true)
                .unhashedPasswordNote(rawPassword)
                .build() : updated.get(0);
    }

    private DevUserDto mapDevUserRow(
            ResultSet rs, int[] remainingProbes, Map<UUID, UserHierarchySnapshot> hierarchyMap) throws java.sql.SQLException {
        UUID id = parseUuidSafely(rs.getObject("id"));
        String fullName = rs.getString("full_name");
        String email = rs.getString("email");
        String status = rs.getString("status");
        String passwordHash = rs.getString("password_hash");
        Timestamp createdAtTs = rs.getTimestamp("created_at");
        Timestamp updatedAtTs = rs.getTimestamp("updated_at");
        Timestamp lastLoginTs = rs.getTimestamp("last_login_at");
        Timestamp lastPwdChangedTs = rs.getTimestamp("last_password_changed_at");
        String role = rs.getString("role");
        String orgName = rs.getString("org_name");
        UUID orgId = parseUuidSafely(rs.getObject("org_id"));

        String normalizedOrgRole = role != null ? role : "UNASSIGNED";
        UserHierarchySnapshot snap = id != null ? hierarchyMap.get(id) : null;
        ResolvedRoleLabels labels = resolveHierarchyRoleLabels(normalizedOrgRole, snap);

        Optional<String> knownPassword = resolveKnownPassword(passwordHash, fullName, remainingProbes);
        return DevUserDto.builder()
                .id(id)
                .fullName(fullName)
                .email(email)
                .status(status)
                .createdAt(createdAtTs != null ? createdAtTs.toInstant() : null)
                .updatedAt(updatedAtTs != null ? updatedAtTs.toInstant() : null)
                .lastLoginAt(lastLoginTs != null ? lastLoginTs.toInstant() : null)
                .lastPasswordChangedAt(lastPwdChangedTs != null ? lastPwdChangedTs.toInstant() : null)
                .role(normalizedOrgRole)
                .hierarchyRole(labels.hierarchyRole())
                .displayRole(labels.displayRole())
                .departmentName(labels.departmentName())
                .teamName(labels.teamName())
                .organizationName(orgName != null ? orgName : "None")
                .organizationId(orgId)
                .passwordKnown(knownPassword.isPresent())
                .unhashedPasswordNote(knownPassword.orElse(UNKNOWN_BCRYPT_NOTE))
                .build();
    }

    private record UserHierarchySnapshot(
            Set<String> ledDepartments,
            Set<String> assistantDepartments,
            Set<String> ledTeams,
            Set<String> assistantTeams,
            Set<String> departments,
            Set<String> teams,
            Set<String> teamMemberRoles,
            String employeeRoleTitle,
            String employeeJobTitle,
            String employmentType
    ) {
        static UserHierarchySnapshot create() {
            return new UserHierarchySnapshot(
                    new LinkedHashSet<>(), new LinkedHashSet<>(),
                    new LinkedHashSet<>(), new LinkedHashSet<>(),
                    new LinkedHashSet<>(), new LinkedHashSet<>(),
                    new LinkedHashSet<>(), null, null, null
            );
        }
    }

    private record ResolvedRoleLabels(
            String hierarchyRole,
            String displayRole,
            String departmentName,
            String teamName
    ) {}

    private Map<UUID, UserHierarchySnapshot> loadUserHierarchyMap() {
        Map<UUID, UserHierarchySnapshot> map = new HashMap<>();

        // 1. Employee primary department & title
        try {
            jdbcTemplate.query(
                    "SELECT e.user_id, e.role_title, e.job_title, e.employment_type, COALESCE(d.name, e.department_name) AS dept_name " +
                    "FROM employees e LEFT JOIN departments d ON e.department_id = d.id " +
                    "WHERE e.user_id IS NOT NULL AND UPPER(COALESCE(e.status, 'ACTIVE')) = 'ACTIVE'",
                    rs -> {
                        UUID uid = parseUuidSafely(rs.getObject("user_id"));
                        if (uid == null) return;
                        UserHierarchySnapshot prev = map.computeIfAbsent(uid, k -> UserHierarchySnapshot.create());
                        String dept = rs.getString("dept_name");
                        if (dept != null && !dept.isBlank() && !"Unassigned".equalsIgnoreCase(dept)) {
                            prev.departments().add(dept.trim());
                        }
                        String rt = rs.getString("role_title");
                        String jt = rs.getString("job_title");
                        String et = rs.getString("employment_type");
                        map.put(uid, new UserHierarchySnapshot(
                                prev.ledDepartments(), prev.assistantDepartments(),
                                prev.ledTeams(), prev.assistantTeams(),
                                prev.departments(), prev.teams(), prev.teamMemberRoles(),
                                (rt != null && !rt.isBlank()) ? rt.trim() : prev.employeeRoleTitle(),
                                (jt != null && !jt.isBlank()) ? jt.trim() : prev.employeeJobTitle(),
                                (et != null && !et.isBlank()) ? et.trim() : prev.employmentType()));
                    });
        } catch (Exception e) {
            log.debug("Could not load employee hierarchy metadata", e);
        }

        // 2. Department Head & Assistant Department Head assignments
        queryHierarchyPair(map,
                "SELECT d.department_head_id AS uid, d.name AS target_name, 'DEPARTMENT_HEAD' AS role_type " +
                "FROM departments d WHERE d.department_head_id IS NOT NULL " +
                "UNION ALL " +
                "SELECT e.user_id AS uid, d.name AS target_name, 'DEPARTMENT_HEAD' AS role_type " +
                "FROM departments d JOIN employees e ON d.head_employee_id = e.id WHERE e.user_id IS NOT NULL " +
                "UNION ALL " +
                "SELECT e.user_id AS uid, d.name AS target_name, 'ASSISTANT_HEAD' AS role_type " +
                "FROM departments d JOIN employees e ON d.assistant_department_head_id = e.id WHERE e.user_id IS NOT NULL " +
                "UNION ALL " +
                "SELECT e.user_id AS uid, d.name AS target_name, dha.role_type " +
                "FROM department_head_assignments dha " +
                "JOIN departments d ON dha.department_id = d.id " +
                "JOIN employees e ON dha.employee_id = e.id " +
                "WHERE dha.is_active = TRUE AND e.user_id IS NOT NULL",
                true);

        // 3. Team Lead & Assistant Team Lead assignments
        queryHierarchyPair(map,
                "SELECT e.user_id AS uid, t.name AS target_name, 'TEAM_LEAD' AS role_type " +
                "FROM teams t JOIN employees e ON t.team_lead_id = e.id " +
                "WHERE e.user_id IS NOT NULL AND UPPER(COALESCE(t.status, 'ACTIVE')) = 'ACTIVE' " +
                "UNION ALL " +
                "SELECT e.user_id AS uid, t.name AS target_name, 'ASSISTANT_LEAD' AS role_type " +
                "FROM teams t JOIN employees e ON t.assistant_team_lead_id = e.id " +
                "WHERE e.user_id IS NOT NULL AND UPPER(COALESCE(t.status, 'ACTIVE')) = 'ACTIVE' " +
                "UNION ALL " +
                "SELECT e.user_id AS uid, t.name AS target_name, tla.role_type " +
                "FROM team_lead_assignments tla " +
                "JOIN teams t ON tla.team_id = t.id " +
                "JOIN employees e ON tla.lead_employee_id = e.id " +
                "WHERE tla.is_active = TRUE AND UPPER(COALESCE(t.status, 'ACTIVE')) = 'ACTIVE' AND e.user_id IS NOT NULL",
                false);

        // 4. Active Team Memberships & roles
        try {
            jdbcTemplate.query(
                    "SELECT e.user_id AS uid, t.name AS team_name, d.name AS dept_name, tm.member_role " +
                    "FROM team_members tm " +
                    "JOIN employees e ON tm.employee_id = e.id " +
                    "JOIN teams t ON tm.team_id = t.id " +
                    "LEFT JOIN departments d ON t.department_id = d.id " +
                    "WHERE tm.status = 'ACTIVE' AND UPPER(COALESCE(t.status, 'ACTIVE')) = 'ACTIVE' AND e.user_id IS NOT NULL",
                    rs -> {
                        UUID uid = parseUuidSafely(rs.getObject("uid"));
                        if (uid == null) return;
                        UserHierarchySnapshot snap = map.computeIfAbsent(uid, k -> UserHierarchySnapshot.create());
                        String tName = rs.getString("team_name");
                        String dName = rs.getString("dept_name");
                        String mRole = rs.getString("member_role");
                        if (tName != null && !tName.isBlank()) snap.teams().add(tName.trim());
                        if (dName != null && !dName.isBlank()) snap.departments().add(dName.trim());
                        if (mRole != null && !mRole.isBlank()) snap.teamMemberRoles().add(mRole.trim());
                    });
        } catch (Exception e) {
            log.debug("Could not load active team memberships for dev portal", e);
        }

        return map;
    }

    private void queryHierarchyPair(Map<UUID, UserHierarchySnapshot> map, String sql, boolean departmentScope) {
        try {
            jdbcTemplate.query(sql, rs -> {
                UUID uid = parseUuidSafely(rs.getObject("uid"));
                if (uid == null) return;
                String targetName = rs.getString("target_name");
                String roleType = rs.getString("role_type");
                if (targetName == null || targetName.isBlank()) return;
                UserHierarchySnapshot snap = map.computeIfAbsent(uid, k -> UserHierarchySnapshot.create());
                boolean isAssistant = roleType != null && roleType.toUpperCase(Locale.ROOT).contains("ASSISTANT");
                if (departmentScope) {
                    snap.departments().add(targetName.trim());
                    if (isAssistant) snap.assistantDepartments().add(targetName.trim());
                    else snap.ledDepartments().add(targetName.trim());
                } else {
                    snap.teams().add(targetName.trim());
                    if (isAssistant) snap.assistantTeams().add(targetName.trim());
                    else snap.ledTeams().add(targetName.trim());
                }
            });
        } catch (Exception e) {
            log.debug("Could not load leadership assignments for dev portal", e);
        }
    }

    private ResolvedRoleLabels resolveHierarchyRoleLabels(String orgRole, UserHierarchySnapshot snap) {
        String deptLabel = snap != null && !snap.departments().isEmpty()
                ? String.join(", ", snap.departments())
                : null;
        String teamLabel = snap != null && !snap.teams().isEmpty()
                ? String.join(", ", snap.teams())
                : null;

        if ("OWNER".equalsIgnoreCase(orgRole)) {
            return new ResolvedRoleLabels("Workspace Owner", "Workspace Owner", deptLabel, teamLabel);
        }
        if ("ADMIN".equalsIgnoreCase(orgRole)) {
            return new ResolvedRoleLabels("Organization Admin", "Organization Admin", deptLabel, teamLabel);
        }
        if (snap != null && !snap.ledDepartments().isEmpty()) {
            String depts = String.join(", ", snap.ledDepartments());
            return new ResolvedRoleLabels("Department Head", "Department Head · " + depts, deptLabel, teamLabel);
        }
        if (snap != null && !snap.assistantDepartments().isEmpty()) {
            String depts = String.join(", ", snap.assistantDepartments());
            return new ResolvedRoleLabels("Assistant Dept Head", "Assistant Dept Head · " + depts, deptLabel, teamLabel);
        }
        if ("MANAGER".equalsIgnoreCase(orgRole)) {
            String ctx = deptLabel != null ? "Manager · " + deptLabel : "Manager";
            return new ResolvedRoleLabels("Manager", ctx, deptLabel, teamLabel);
        }
        if (snap != null && !snap.ledTeams().isEmpty()) {
            String teams = String.join(", ", snap.ledTeams());
            return new ResolvedRoleLabels("Team Lead", "Team Lead · " + teams, deptLabel, teamLabel);
        }
        if (snap != null && !snap.assistantTeams().isEmpty()) {
            String teams = String.join(", ", snap.assistantTeams());
            return new ResolvedRoleLabels("Assistant Team Lead", "Assistant Team Lead · " + teams, deptLabel, teamLabel);
        }
        if (isInternSnapshot(snap)) {
            String ctx = teamLabel != null ? "Intern · " + teamLabel : (deptLabel != null ? "Intern · " + deptLabel : "Intern");
            return new ResolvedRoleLabels("Intern", ctx, deptLabel, teamLabel);
        }
        if (snap != null && !snap.teamMemberRoles().isEmpty()) {
            String specific = snap.teamMemberRoles().stream()
                    .filter(r -> !"Member".equalsIgnoreCase(r))
                    .findFirst()
                    .orElse("Employee");
            String ctx = teamLabel != null ? specific + " · " + teamLabel : specific;
            return new ResolvedRoleLabels(specific, ctx, deptLabel, teamLabel);
        }
        if (snap != null && snap.employeeRoleTitle() != null && !"Employee".equalsIgnoreCase(snap.employeeRoleTitle())
                && !"Member".equalsIgnoreCase(snap.employeeRoleTitle())) {
            String ctx = deptLabel != null ? snap.employeeRoleTitle() + " · " + deptLabel : snap.employeeRoleTitle();
            return new ResolvedRoleLabels(snap.employeeRoleTitle(), ctx, deptLabel, teamLabel);
        }
        String ctx = teamLabel != null ? "Employee · " + teamLabel
                : (deptLabel != null ? "Employee · " + deptLabel : "Employee");
        return new ResolvedRoleLabels("Employee", ctx, deptLabel, teamLabel);
    }

    private static boolean isInternSnapshot(UserHierarchySnapshot snap) {
        if (snap == null) return false;
        String combined = String.join(" ",
                snap.employeeJobTitle() != null ? snap.employeeJobTitle() : "",
                snap.employmentType() != null ? snap.employmentType() : "",
                snap.employeeRoleTitle() != null ? snap.employeeRoleTitle() : "",
                String.join(" ", snap.teamMemberRoles())
        ).toLowerCase(Locale.ROOT);
        return combined.contains("intern");
    }

    private UUID parseUuidSafely(Object val) {
        if (val == null) return null;
        if (val instanceof UUID u) return u;
        try {
            return UUID.fromString(String.valueOf(val));
        } catch (Exception ignored) {
            return null;
        }
    }

    private Optional<String> resolveKnownPassword(String passwordHash, String fullName, int[] remainingProbes) {
        if (passwordHash == null || passwordHash.isBlank()) {
            return Optional.empty();
        }
        Optional<String> cached = knownPasswordByHash.get(passwordHash);
        if (cached != null) {
            return cached;
        }
        if (remainingProbes[0] <= 0) {
            return Optional.empty();
        }
        remainingProbes[0]--;
        List<String> candidates = new ArrayList<>();
        candidates.add(WorkspaceDemoSeederService.DEFAULT_SEED_PASSWORD);
        if (fullName != null && !fullName.isBlank()) {
            String first = fullName.trim().split("\\s+")[0].replaceAll("[^A-Za-z0-9]", "");
            if (!first.isBlank()) {
                String capitalized = Character.toUpperCase(first.charAt(0)) + first.substring(1).toLowerCase(Locale.ROOT);
                candidates.add(capitalized + "@Brick26!");
            }
        }
        Optional<String> resolved = Optional.empty();
        for (String candidate : candidates) {
            if (passwordEncoder.matches(candidate, passwordHash)) {
                resolved = Optional.of(candidate);
                break;
            }
        }
        knownPasswordByHash.put(passwordHash, resolved);
        return resolved;
    }

    @Transactional
    public AuthResponse loginAsUser(UUID userId, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadRequestException("User not found with id: " + userId));

        UserDetails userDetails = customUserDetailsService.loadUserByUsername(user.getEmail());

        Authentication auth = new UsernamePasswordAuthenticationToken(
                userDetails,
                null,
                userDetails.getAuthorities()
        );

        httpRequest.getSession(true);
        httpRequest.changeSessionId();

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        CustomUserDetails cud = (CustomUserDetails) userDetails;
        Organization activeOrg = cud.getActiveOrganizationId() != null
                ? organizationRepository.findById(cud.getActiveOrganizationId()).orElse(null)
                : null;
        profileSecurityService.recordSuccessfulLogin(user, activeOrg, "SSO", null, httpRequest);

        UserProfileDto profile = UserProfileDto.builder()
                .id(cud.getId())
                .fullName(cud.getFullName())
                .email(cud.getEmail())
                .status(cud.getStatus())
                .activeOrganizationId(cud.getActiveOrganizationId())
                .activeOrganizationName(cud.getActiveOrganizationName())
                .role(cud.getActiveRole())
                .initials(UserProfileDto.computeInitials(cud.getFullName()))
                .build();

        log.info("Developer portal login-as successful: user {} ({})", user.getId(), user.getEmail());

        return AuthResponse.builder()
                .authenticated(true)
                .user(profile)
                .build();
    }

    public DevOverviewDto getDevOverview() {
        String dbProduct = "PostgreSQL";
        String dbVersion = "17";
        String dbName = "brick";

        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            dbProduct = meta.getDatabaseProductName();
            dbVersion = meta.getDatabaseProductVersion();
            dbName = conn.getCatalog();
            if (dbName == null) dbName = conn.getSchema();
        } catch (Exception e) {
            log.warn("Could not read database overview metadata", e);
        }

        List<String> tables = getPublicTableNames();
        long userCount = 0;
        long orgCount = 0;

        try {
            Long uc = jdbcTemplate.queryForObject("SELECT count(*) FROM users", Long.class);
            if (uc != null) userCount = uc;
        } catch (Exception ignored) {}

        try {
            Long oc = jdbcTemplate.queryForObject("SELECT count(*) FROM organizations", Long.class);
            if (oc != null) orgCount = oc;
        } catch (Exception ignored) {}

        return DevOverviewDto.builder()
                .databaseProduct(dbProduct)
                .databaseVersion(dbVersion)
                .databaseName(dbName)
                .tableCount(tables.size())
                .userCount(userCount)
                .organizationCount(orgCount)
                .serverTimestamp(Instant.now())
                .status("CONNECTED")
                .build();
    }
}
