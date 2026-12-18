package com.brick.profile;

import com.brick.activity.repository.AuditLogRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.entity.UserLoginEvent;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.repository.UserLoginEventRepository;
import com.brick.profile.repository.UserLoginFailureRepository;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.profile.repository.UserSessionRepository;
import com.brick.profile.service.LoginEventRecorder;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.entity.TeamLeadAssignment;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.*;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class LoginActivityIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserProfileRepository userProfileRepository;
    @Autowired private UserPreferenceRepository userPreferenceRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private TeamMemberRepository teamMemberRepository;
    @Autowired private TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    @Autowired private WorkspaceSettingRepository workspaceSettingRepository;
    @Autowired private UserLoginEventRepository loginEventRepository;
    @Autowired private UserLoginFailureRepository loginFailureRepository;
    @Autowired private UserSessionRepository sessionRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private LoginEventRecorder loginEventRecorder;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;
    private Organization otherOrg;
    private User ownerUser;
    private User teamLeadUser;
    private User memberUser;
    private User otherOrgOwner;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String s = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(Organization.builder()
                .name("LoginOrg-" + s)
                .status(OrganizationStatus.ACTIVE)
                .build());
        otherOrg = organizationRepository.save(Organization.builder()
                .name("OtherLoginOrg-" + s)
                .status(OrganizationStatus.ACTIVE)
                .build());

        workspaceSettingRepository.save(WorkspaceSetting.builder()
                .organization(org)
                .workspaceName(org.getName())
                .workspaceUrl("login-" + s + ".brick.app")
                .timezone("Asia/Kolkata")
                .loginRetentionDays(365)
                .build());

        ownerUser = createUser("Owner-" + s, "la_owner_" + s + "@brick.app", org, MembershipRole.OWNER, "Owner");
        teamLeadUser = createUser("Lead-" + s, "la_lead_" + s + "@brick.app", org, MembershipRole.MEMBER, "Team Lead");
        memberUser = createUser("Member-" + s, "la_member_" + s + "@brick.app", org, MembershipRole.MEMBER, "Developer");
        otherOrgOwner = createUser("Other-" + s, "la_other_" + s + "@brick.app", otherOrg, MembershipRole.OWNER, "Owner");

        Department dept = departmentRepository.save(Department.builder()
                .organization(org)
                .name("Eng-" + s)
                .departmentCode("D-" + s.toUpperCase())
                .build());

        Employee leadEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), teamLeadUser.getId()).orElseThrow();
        Employee memEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), memberUser.getId()).orElseThrow();
        leadEmp.setDepartment(dept);
        leadEmp.setDepartmentName(dept.getName());
        memEmp.setDepartment(dept);
        memEmp.setDepartmentName(dept.getName());
        employeeRepository.save(leadEmp);
        employeeRepository.save(memEmp);

        Team team = teamRepository.save(Team.builder()
                .organization(org)
                .department(dept)
                .name("Backend-" + s)
                .code("BE-" + s.toUpperCase())
                .description("Backend platform team for integration testing")
                .teamLead(leadEmp)
                .status("ACTIVE")
                .build());

        teamMemberRepository.save(TeamMember.builder().organization(org).team(team).employee(leadEmp).build());
        teamMemberRepository.save(TeamMember.builder().organization(org).team(team).employee(memEmp).build());
        teamLeadAssignmentRepository.save(TeamLeadAssignment.builder()
                .organization(org).team(team).leadEmployee(leadEmp).roleType("TEAM_LEAD").active(true).build());
    }

    private User createUser(String fullName, String email, Organization targetOrg, MembershipRole role, String title) {
        User u = userRepository.save(User.builder()
                .fullName(fullName)
                .email(email)
                .passwordHash(passwordEncoder.encode("Secret123!"))
                .status(UserStatus.ACTIVE)
                .build());
        userProfileRepository.save(UserProfile.builder()
                .user(u)
                .jobTitle(title)
                .loginTrackingStartedAt(Instant.now().minusSeconds(86400L * 180))
                .build());
        userPreferenceRepository.save(UserPreference.builder()
                .user(u)
                .timezone("Asia/Kolkata")
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(targetOrg)
                .user(u)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        employeeRepository.save(Employee.builder()
                .organization(targetOrg)
                .user(u)
                .fullName(fullName)
                .initials(fullName.substring(0, Math.min(2, fullName.length())).toUpperCase())
                .email(email)
                .jobTitle(title)
                .status("ACTIVE")
                .build());
        return u;
    }

    private MockHttpSession loginAs(String email, String password, String userAgent) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .header("User-Agent", userAgent)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Successful logins increment heatmap, failed passwords do not, page/API calls do not duplicate, duplicate auth keys deduplicate")
    void testAuthRecordingAccuracyAndFailureSeparation() throws Exception {
        mockMvc.perform(get("/api/profile/me/login-activity"))
                .andExpect(status().isUnauthorized());

        long failuresBefore = loginFailureRepository.count();
        // Failed password attempts must go only to user_login_failures
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .header("User-Agent", "Mozilla/5.0 Chrome/126.0 Windows NT 10.0")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + memberUser.getEmail() + "\",\"password\":\"WrongPass!\"}"))
                    .andExpect(status().isUnauthorized());
        }
        assertThat(loginFailureRepository.count()).isGreaterThanOrEqualTo(failuresBefore + 3);
        assertThat(loginEventRepository.countByOrganizationIdAndUserIdAndLoginAtGreaterThanEqual(
                org.getId(), memberUser.getId(), Instant.now().minusSeconds(3600))).isZero();

        // Two genuine logins on different sessions/devices today
        MockHttpSession sess1 = loginAs(memberUser.getEmail(), "Secret123!", "Mozilla/5.0 Chrome/126.0 Windows NT 10.0");
        MockHttpSession sess2 = loginAs(memberUser.getEmail(), "Secret123!", "Mozilla/5.0 Firefox/128.0 Macintosh");

        // Regular /api/auth/me calls must NOT create extra login events
        mockMvc.perform(get("/api/auth/me").session(sess1)).andExpect(status().isOk());
        mockMvc.perform(get("/api/profile/me/login-activity").session(sess1)).andExpect(status().isOk());

        // Duplicate idempotency callback key must deduplicate
        String dupKey = "sso-cb-" + UUID.randomUUID();
        UserLoginEvent first = loginEventRecorder.recordSuccessfulLogin(memberUser, org, null, "GOOGLE", dupKey, null);
        UserLoginEvent second = loginEventRecorder.recordSuccessfulLogin(memberUser, org, null, "GOOGLE", dupKey, null);
        assertThat(first).isNotNull();
        assertThat(second).isNull();

        LocalDate todayIst = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        mockMvc.perform(get("/api/profile/me/login-activity")
                        .param("month", YearMonth.from(todayIst).toString())
                        .session(sess1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.totalLogins").value(3))
                .andExpect(jsonPath("$.data.summary.activeDays").value(1))
                .andExpect(jsonPath("$.data.summary.currentStreak").value(1));

        mockMvc.perform(get("/api/profile/me/login-activity/days/" + todayIst)
                        .session(sess1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalLogins").value(3))
                .andExpect(jsonPath("$.data.sessions.length()").value(3));

        // Active sessions list & revoke another session
        MvcResult sessionsRes = mockMvc.perform(get("/api/profile/me/sessions").session(sess1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn();
        String body = sessionsRes.getResponse().getContentAsString();
        assertThat(body).contains("Google Chrome").contains("Mozilla Firefox");
        // Verify sess2 exists and can be revoked from sess1
        var allSess = sessionRepository.findByUserIdAndIsRevokedFalseOrderByLastActiveAtDesc(memberUser.getId());
        assertThat(allSess).hasSize(2);
        UUID otherSessId = allSess.stream()
                .filter(x -> "Mozilla Firefox".equals(x.getBrowser()))
                .findFirst().orElseThrow().getId();

        mockMvc.perform(delete("/api/profile/me/sessions/" + otherSessId)
                        .with(csrf())
                        .session(sess1))
                .andExpect(status().isOk());
        assertThat(sessionRepository.findByUserIdAndIsRevokedFalseOrderByLastActiveAtDesc(memberUser.getId())).hasSize(1);

        // Revoked sess2 must now reject API access with 401
        mockMvc.perform(get("/api/profile/me/login-activity").session(sess2))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Monthly calculation handles 28/29/31-day months, UTC-to-IST boundary grouping, historical/before-tracking/retention states, and future month block")
    void testMonthlyCalculationsTimezonesAndRetention() throws Exception {
        ZoneId ist = ZoneId.of("Asia/Kolkata");
        LocalDate todayIst = LocalDate.now(ist);
        YearMonth currentYm = YearMonth.from(todayIst);

        // Ensure tracking start goes back far enough for Feb 2024 leap test and retention
        UserProfile prof = userProfileRepository.findByUserId(memberUser.getId()).orElseThrow();
        prof.setLoginTrackingStartedAt(LocalDate.of(2026, 2, 1).atStartOfDay(ist).toInstant());
        userProfileRepository.save(prof);

        WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(org.getId()).orElseThrow();
        ws.setLoginRetentionDays(400);
        workspaceSettingRepository.save(ws);

        // Insert boundary events if 2026-03 and 2026-02 are in past relative to todayIst
        // 2026-02-28 20:00 UTC = 2026-03-01 01:30 IST (must count under March 1, NOT February!)
        Instant boundaryMarch1Ist = LocalDateTime.of(2026, 2, 28, 20, 0).toInstant(ZoneOffset.UTC);
        // 5 logins on 2026-03-02 10:00 IST => intensity level 4
        Instant mar2Ist = LocalDateTime.of(2026, 3, 2, 4, 30).toInstant(ZoneOffset.UTC);

        saveEvent(memberUser, org, boundaryMarch1Ist, ist.getId());
        for (int i = 0; i < 5; i++) {
            saveEvent(memberUser, org, mar2Ist.plusSeconds(i * 120L), ist.getId());
        }

        MockHttpSession sess = loginAs(memberUser.getEmail(), "Secret123!", "Chrome/126 Windows");

        // March 2026 (31 days, 2 consecutive active days Mar 1 & Mar 2, intensity 4 on Mar 2)
        mockMvc.perform(get("/api/profile/me/login-activity").param("month", "2026-03").session(sess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days.length()").value(31))
                .andExpect(jsonPath("$.data.days[0].date").value("2026-03-01"))
                .andExpect(jsonPath("$.data.days[0].loginCount").value(1))
                .andExpect(jsonPath("$.data.days[0].intensity").value(1))
                .andExpect(jsonPath("$.data.days[1].date").value("2026-03-02"))
                .andExpect(jsonPath("$.data.days[1].loginCount").value(5))
                .andExpect(jsonPath("$.data.days[1].intensity").value(4))
                .andExpect(jsonPath("$.data.summary.longestStreak").value(2))
                .andExpect(jsonPath("$.data.summary.totalLogins").value(6));

        // February 2026 (28 days, 0 logins => NO_LOGINS, average 0.0)
        mockMvc.perform(get("/api/profile/me/login-activity").param("month", "2026-02").session(sess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days.length()").value(28))
                .andExpect(jsonPath("$.data.historyStatus").value("NO_LOGINS"))
                .andExpect(jsonPath("$.data.summary.averageLoginsPerActiveDay").value(0.0));

        // Empty date day details
        mockMvc.perform(get("/api/profile/me/login-activity/days/2026-02-14").session(sess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalLogins").value(0))
                .andExpect(jsonPath("$.data.message").value("No successful login recorded on this date."));

        // January 2026 (before tracking started 2026-02-01, within 400-day retention => BEFORE_TRACKING)
        mockMvc.perform(get("/api/profile/me/login-activity").param("month", "2026-01").session(sess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days.length()").value(31))
                .andExpect(jsonPath("$.data.historyAvailable").value(false))
                .andExpect(jsonPath("$.data.historyStatus").value("BEFORE_TRACKING"));

        // Year 2024-02 (29 days leap month, outside 400-day retention => RETENTION_EXPIRED)
        mockMvc.perform(get("/api/profile/me/login-activity").param("month", "2024-02").session(sess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days.length()").value(29))
                .andExpect(jsonPath("$.data.historyAvailable").value(false))
                .andExpect(jsonPath("$.data.historyStatus").value("RETENTION_EXPIRED"));

        // Future month rejected with 400 Bad Request
        YearMonth nextYm = currentYm.plusMonths(1);
        mockMvc.perform(get("/api/profile/me/login-activity").param("month", nextYm.toString()).session(sess))
                .andExpect(status().isBadRequest());

        // Lifetime & Recent pagination endpoints
        mockMvc.perform(get("/api/profile/me/login-activity/lifetime").session(sess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalSuccessfulLogins").value(7))
                .andExpect(jsonPath("$.data.mostActiveMonth").value("2026-03"));

        mockMvc.perform(get("/api/profile/me/login-activity/recent").param("page", "0").param("size", "5").session(sess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(7))
                .andExpect(jsonPath("$.data.items.length()").value(5));
    }

    @Test
    @DisplayName("Team Lead and cross-org users are denied admin login inspection (403); Owner succeeds and is audited")
    void testSecurityPermissionsAndAdminAuditLogging() throws Exception {
        MockHttpSession memberSess = loginAs(memberUser.getEmail(), "Secret123!", "Chrome/126 Windows");
        MockHttpSession leadSess = loginAs(teamLeadUser.getEmail(), "Secret123!", "Chrome/126 Windows");
        MockHttpSession ownerSess = loginAs(ownerUser.getEmail(), "Secret123!", "Chrome/126 Windows");
        MockHttpSession otherOwnerSess = loginAs(otherOrgOwner.getEmail(), "Secret123!", "Chrome/126 Windows");

        // Normal member cannot inspect admin endpoint (even for self or others)
        mockMvc.perform(get("/api/admin/employees/" + memberUser.getId() + "/login-activity").session(memberSess))
                .andExpect(status().isForbidden());

        // Team Lead cannot automatically inspect team member's login history
        mockMvc.perform(get("/api/admin/employees/" + memberUser.getId() + "/login-activity").session(leadSess))
                .andExpect(status().isForbidden());

        // Cross-org Owner cannot inspect memberUser's records
        mockMvc.perform(get("/api/admin/employees/" + memberUser.getId() + "/login-activity").session(otherOwnerSess))
                .andExpect(status().isForbidden());

        // Same-org Owner can inspect member's login activity & daily details, and audit logs are recorded
        LocalDate todayIst = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        long auditsBefore = auditLogRepository.count();

        mockMvc.perform(get("/api/admin/employees/" + memberUser.getId() + "/login-activity").session(ownerSess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.totalLogins").value(1));

        mockMvc.perform(get("/api/admin/employees/" + memberUser.getId() + "/login-activity/days/" + todayIst).session(ownerSess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalLogins").value(1));

        assertThat(auditLogRepository.count()).isGreaterThanOrEqualTo(auditsBefore + 2);
    }

    private void saveEvent(User u, Organization targetOrg, Instant atUtc, String tz) {
        loginEventRepository.save(UserLoginEvent.builder()
                .organization(targetOrg)
                .user(u)
                .authEventKey(UUID.randomUUID().toString())
                .eventType("LOGIN_SUCCESS")
                .loginAt(atUtc)
                .timezoneAtLogin(tz)
                .authenticationMethod("PASSWORD")
                .deviceType("Desktop")
                .browser("Google Chrome")
                .operatingSystem("Windows")
                .ipAddress("127.0.0.1")
                .locationEstimate("Localhost / Private Network")
                .build());
    }
}
