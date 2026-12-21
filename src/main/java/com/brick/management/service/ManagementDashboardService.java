package com.brick.management.service;

import com.brick.common.exception.ResourceNotFoundException;
import com.brick.management.dto.ManagementDashboardDto;
import com.brick.management.dto.ManagementDashboardDto.BreakdownItemDto;
import com.brick.management.dto.ManagementDashboardDto.OrganizationSummaryDto;
import com.brick.management.dto.ManagementDashboardDto.UserSummaryDto;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Service
@Profile({"dev", "local", "test"})
@RequiredArgsConstructor
public class ManagementDashboardService {

    private final JdbcTemplate jdbcTemplate;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;

    @Transactional
    public void setOrganizationStatus(UUID orgId, OrganizationStatus status) {
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + orgId));
        org.setStatus(status);
        organizationRepository.save(org);
    }

    @Transactional
    public void setUserStatus(UUID userId, UserStatus status) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        user.setStatus(status);
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public ManagementDashboardDto getDashboard() {
        long totalUsers = queryLong("SELECT COUNT(*) FROM users");
        long activeUsers = queryLong("SELECT COUNT(*) FROM users WHERE UPPER(status) = 'ACTIVE'");
        long inactiveUsers = Math.max(0L, totalUsers - activeUsers);

        long totalOrgs = queryLong("SELECT COUNT(*) FROM organizations");
        long orgAccounts = queryLong("SELECT COUNT(*) FROM organizations WHERE UPPER(account_type) = 'ORGANIZATION'");
        long personalAccounts = queryLong("SELECT COUNT(*) FROM organizations WHERE UPPER(account_type) = 'PERSONAL'");
        long activeOrgs = queryLong("SELECT COUNT(*) FROM organizations WHERE UPPER(status) = 'ACTIVE'");

        long totalEmployees = queryLong("SELECT COUNT(*) FROM employees");
        long totalDepartments = queryLong("SELECT COUNT(*) FROM departments");
        long totalTeams = queryLong("SELECT COUNT(*) FROM teams");
        long totalProjects = queryLong("SELECT COUNT(*) FROM projects");
        long totalTasks = queryLong("SELECT COUNT(*) FROM tasks");

        List<OrganizationSummaryDto> organizations = fetchOrganizationSummaries();
        List<UserSummaryDto> recentUsers = fetchRecentUsers();

        long sumMembers = 0L;
        String largestOrgName = null;
        long largestOrgMemberCount = 0L;
        Map<String, Long> sizeBuckets = new LinkedHashMap<>();
        sizeBuckets.put("Personal (1)", 0L);
        sizeBuckets.put("Small (1–10)", 0L);
        sizeBuckets.put("Growing (11–50)", 0L);
        sizeBuckets.put("Mid-Market (51–200)", 0L);
        sizeBuckets.put("Enterprise (201+)", 0L);

        Map<String, Long> industryMap = new LinkedHashMap<>();
        Map<String, Long> orgStatusMap = new LinkedHashMap<>();

        for (OrganizationSummaryDto org : organizations) {
            sumMembers += org.getMemberCount();
            if (org.getMemberCount() >= largestOrgMemberCount) {
                largestOrgMemberCount = org.getMemberCount();
                largestOrgName = org.getName();
            }

            String bucket = resolveSizeBucket(org);
            sizeBuckets.merge(bucket, 1L, Long::sum);

            String industry = (org.getIndustry() != null && !org.getIndustry().isBlank())
                    ? org.getIndustry().trim()
                    : ("PERSONAL".equalsIgnoreCase(org.getAccountType()) ? "Personal" : "Unspecified");
            industryMap.merge(industry, 1L, Long::sum);

            String status = (org.getStatus() != null && !org.getStatus().isBlank())
                    ? org.getStatus().toUpperCase(Locale.ROOT)
                    : "UNKNOWN";
            orgStatusMap.merge(status, 1L, Long::sum);
        }

        double avgMembers = totalOrgs > 0 ? Math.round((sumMembers * 100.0) / totalOrgs) / 100.0 : 0.0;

        List<BreakdownItemDto> orgsBySize = sizeBuckets.entrySet().stream()
                .map(e -> BreakdownItemDto.builder().label(e.getKey()).count(e.getValue()).build())
                .toList();

        List<BreakdownItemDto> orgsByIndustry = industryMap.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .map(e -> BreakdownItemDto.builder().label(e.getKey()).count(e.getValue()).build())
                .toList();

        List<BreakdownItemDto> orgsByStatus = orgStatusMap.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .map(e -> BreakdownItemDto.builder().label(e.getKey()).count(e.getValue()).build())
                .toList();

        List<BreakdownItemDto> usersByStatus = fetchUsersByStatus();

        return ManagementDashboardDto.builder()
                .totalUsers(totalUsers)
                .activeUsers(activeUsers)
                .inactiveOrSuspendedUsers(inactiveUsers)
                .totalOrganizations(totalOrgs)
                .organizationAccounts(orgAccounts)
                .personalAccounts(personalAccounts)
                .activeOrganizations(activeOrgs)
                .totalEmployees(totalEmployees)
                .totalDepartments(totalDepartments)
                .totalTeams(totalTeams)
                .totalProjects(totalProjects)
                .totalTasks(totalTasks)
                .avgMembersPerOrganization(avgMembers)
                .largestOrgName(largestOrgName)
                .largestOrgMemberCount(largestOrgMemberCount)
                .generatedAt(Instant.now())
                .organizationsBySize(orgsBySize)
                .organizationsByIndustry(orgsByIndustry)
                .organizationsByStatus(orgsByStatus)
                .usersByStatus(usersByStatus)
                .organizations(organizations)
                .recentUsers(recentUsers)
                .build();
    }

    private String resolveSizeBucket(OrganizationSummaryDto org) {
        if ("PERSONAL".equalsIgnoreCase(org.getAccountType())) {
            return "Personal (1)";
        }
        long members = org.getMemberCount();
        if (members <= 10) return "Small (1–10)";
        if (members <= 50) return "Growing (11–50)";
        if (members <= 200) return "Mid-Market (51–200)";
        return "Enterprise (201+)";
    }

    private List<OrganizationSummaryDto> fetchOrganizationSummaries() {
        String sql = """
                SELECT o.id,
                       o.name,
                       o.account_type,
                       o.industry,
                       o.company_size,
                       o.status,
                       o.organization_email,
                       o.created_at,
                       (SELECT COUNT(*) FROM organization_memberships m WHERE m.organization_id = o.id AND UPPER(m.status) = 'ACTIVE') AS member_count,
                       (SELECT COUNT(*) FROM employees e WHERE e.organization_id = o.id) AS employee_count,
                       (SELECT COUNT(*) FROM departments d WHERE d.organization_id = o.id) AS department_count,
                       (SELECT COUNT(*) FROM teams t WHERE t.organization_id = o.id) AS team_count,
                       (SELECT COUNT(*) FROM projects p WHERE p.organization_id = o.id) AS project_count,
                       (SELECT COUNT(*) FROM tasks tk WHERE tk.organization_id = o.id) AS task_count
                FROM organizations o
                ORDER BY o.created_at DESC
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> OrganizationSummaryDto.builder()
                .id(toUuid(rs.getObject("id")))
                .name(rs.getString("name"))
                .accountType(rs.getString("account_type"))
                .industry(rs.getString("industry"))
                .companySize(rs.getString("company_size"))
                .status(rs.getString("status"))
                .organizationEmail(rs.getString("organization_email"))
                .createdAt(toInstant(rs.getTimestamp("created_at")))
                .memberCount(rs.getLong("member_count"))
                .employeeCount(rs.getLong("employee_count"))
                .departmentCount(rs.getLong("department_count"))
                .teamCount(rs.getLong("team_count"))
                .projectCount(rs.getLong("project_count"))
                .taskCount(rs.getLong("task_count"))
                .build());
    }

    private List<UserSummaryDto> fetchRecentUsers() {
        String sql = """
                SELECT u.id,
                       u.full_name,
                       u.email,
                       u.status,
                       u.last_login_at,
                       u.created_at,
                       (SELECT COUNT(*) FROM organization_memberships m WHERE m.user_id = u.id AND UPPER(m.status) = 'ACTIVE') AS org_count
                FROM users u
                ORDER BY u.created_at DESC
                LIMIT 50
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> UserSummaryDto.builder()
                .id(toUuid(rs.getObject("id")))
                .fullName(rs.getString("full_name"))
                .email(rs.getString("email"))
                .status(rs.getString("status"))
                .lastLoginAt(toInstant(rs.getTimestamp("last_login_at")))
                .createdAt(toInstant(rs.getTimestamp("created_at")))
                .organizationCount(rs.getLong("org_count"))
                .build());
    }

    private List<BreakdownItemDto> fetchUsersByStatus() {
        String sql = "SELECT UPPER(status) AS label, COUNT(*) AS cnt FROM users GROUP BY UPPER(status) ORDER BY cnt DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> BreakdownItemDto.builder()
                .label(rs.getString("label"))
                .count(rs.getLong("cnt"))
                .build());
    }

    private long queryLong(String sql) {
        Long val = jdbcTemplate.queryForObject(sql, Long.class);
        return val != null ? val : 0L;
    }

    private UUID toUuid(Object val) {
        if (val == null) return null;
        if (val instanceof UUID uuid) return uuid;
        return UUID.fromString(val.toString());
    }

    private Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }
}
