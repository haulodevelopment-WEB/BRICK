package com.brick.team;

import com.brick.activity.repository.AuditLogRepository;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Acceptance tests verifying BRICK Teams Page role-based visibility, query scoping,
 * capability enforcement, safeguard rules, reports/calendar scoping, and security denial audits.
 */
@SpringBootTest
@ActiveProfiles("test")
public class TeamRoleRbacIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;
    private Organization otherOrg;

    private User ownerUser;
    private User managerQaUser;
    private User johnUser;
    private User sarahUser;
    private User alexUser;
    private User qaLeadUser;
    private User davidUser;
    private User peterUser;
    private User miaUser;
    private User chloeUser;
    private User otherOwnerUser;

    private Employee managerQaEmp;
    private Employee johnEmp;
    private Employee sarahEmp;
    private Employee alexEmp;
    private Employee qaLeadEmp;
    private Employee davidEmp;
    private Employee peterEmp;
    private Employee miaEmp;
    private Employee chloeEmp;
    private Employee otherOwnerEmp;

    private UUID engDeptId;
    private UUID designDeptId;
    private UUID backendTeamId;
    private UUID qaTeamId;
    private UUID designTeamId;
    private UUID otherOrgTeamId;
    private UUID backendProjId;

    private MockHttpSession ownerSession;
    private MockHttpSession managerQaSession;
    private MockHttpSession johnSession;
    private MockHttpSession alexSession;
    private MockHttpSession peterSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").with(csrf()))
                .build();

        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Brick Teams Corp")
                .status(OrganizationStatus.ACTIVE)
                .build());
        otherOrg = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("External Rival Inc")
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerUser = createUser(org, "owner.t@brick.test", "Olivia Owner", MembershipRole.OWNER);
        managerQaUser = createUser(org, "maya.qa@brick.test", "Maya QA Manager", MembershipRole.MANAGER);
        johnUser = createUser(org, "john.eng@brick.test", "John Head", MembershipRole.MEMBER);
        sarahUser = createUser(org, "sarah.des@brick.test", "Sarah Head", MembershipRole.MEMBER);
        alexUser = createUser(org, "alex.back@brick.test", "Alex BackendLead", MembershipRole.MEMBER);
        qaLeadUser = createUser(org, "quinn.qa@brick.test", "Quinn QALead", MembershipRole.MEMBER);
        davidUser = createUser(org, "david.des@brick.test", "David DesignLead", MembershipRole.MEMBER);
        peterUser = createUser(org, "peter.eng@brick.test", "Peter Engineer", MembershipRole.MEMBER);
        miaUser = createUser(org, "mia.eng@brick.test", "Mia Backend", MembershipRole.MEMBER);
        chloeUser = createUser(org, "chloe.des@brick.test", "Chloe Designer", MembershipRole.MEMBER);
        otherOwnerUser = createUser(otherOrg, "rival@rival.test", "Rival Owner", MembershipRole.OWNER);

        createEmployee(org, ownerUser, "TM-01", "Olivia Owner", "CEO", "Owner");
        managerQaEmp = createEmployee(org, managerQaUser, "TM-02", "Maya QA Manager", "QA Delivery Manager", "Manager");
        johnEmp = createEmployee(org, johnUser, "TM-03", "John Head", "VP Engineering", "Employee");
        sarahEmp = createEmployee(org, sarahUser, "TM-04", "Sarah Head", "VP Design", "Employee");
        alexEmp = createEmployee(org, alexUser, "TM-05", "Alex BackendLead", "Backend Lead", "Employee");
        qaLeadEmp = createEmployee(org, qaLeadUser, "TM-06", "Quinn QALead", "QA Lead", "Employee");
        davidEmp = createEmployee(org, davidUser, "TM-07", "David DesignLead", "Design Lead", "Employee");
        peterEmp = createEmployee(org, peterUser, "TM-08", "Peter Engineer", "Software Engineer", "Employee");
        miaEmp = createEmployee(org, miaUser, "TM-09", "Mia Backend", "API Engineer", "Employee");
        chloeEmp = createEmployee(org, chloeUser, "TM-10", "Chloe Designer", "UX Designer", "Employee");
        otherOwnerEmp = createEmployee(otherOrg, otherOwnerUser, "RV-01", "Rival Owner", "CEO", "Owner");

        ownerSession = login("owner.t@brick.test");
        managerQaSession = login("maya.qa@brick.test");
        johnSession = login("john.eng@brick.test");
        alexSession = login("alex.back@brick.test");
        peterSession = login("peter.eng@brick.test");
        MockHttpSession rivalSession = login("rival@rival.test");

        engDeptId = createDepartment(ownerSession, "Engineering", "Core Eng", johnEmp.getId(),
                new UUID[]{alexEmp.getId(), qaLeadEmp.getId(), peterEmp.getId(), miaEmp.getId(), managerQaEmp.getId()});
        designDeptId = createDepartment(ownerSession, "Design", "Brand & UI", sarahEmp.getId(),
                new UUID[]{davidEmp.getId(), chloeEmp.getId()});

        backendTeamId = createTeam(ownerSession, "Backend Team", engDeptId, alexEmp.getId(),
                new UUID[]{peterEmp.getId(), miaEmp.getId()});
        qaTeamId = createTeam(ownerSession, "QA Team", engDeptId, qaLeadEmp.getId(),
                new UUID[]{});
        designTeamId = createTeam(ownerSession, "Frontend Design Team", designDeptId, davidEmp.getId(),
                new UUID[]{chloeEmp.getId()});

        UUID rivalDeptId = createDepartment(rivalSession, "Rival Ops", "External Dept", otherOwnerEmp.getId(), new UUID[]{});
        otherOrgTeamId = createTeam(rivalSession, "Secret Rival Team", rivalDeptId, otherOwnerEmp.getId(), new UUID[]{});

        // Scope Maya strictly to QA Team
        mockMvc.perform(post("/api/settings/manager-scopes")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "scopeType": "TEAM",
                                  "targetId": "%s",
                                  "canManageWork": true,
                                  "canApproveRequests": true,
                                  "canViewAttendance": false
                                }
                                """.formatted(managerQaUser.getId(), qaTeamId)))
                .andExpect(status().isCreated());

        // Project + Tasks + Calendar Events for Backend Team & Design Team
        MvcResult bpRes = mockMvc.perform(post("/api/projects")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Core API v2",
                                  "description": "Backend delivery",
                                  "departmentId": "%s",
                                  "teamId": "%s",
                                  "ownerId": "%s"
                                }
                                """.formatted(engDeptId, backendTeamId, johnUser.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        backendProjId = UUID.fromString(JsonPath.read(bpRes.getResponse().getContentAsString(), "$.id"));

        mockMvc.perform(post("/api/projects")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Design System",
                                  "description": "Design tokens",
                                  "departmentId": "%s",
                                  "teamId": "%s",
                                  "ownerId": "%s"
                                }
                                """.formatted(designDeptId, designTeamId, sarahUser.getId())))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/tasks")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Build OAuth Token Service",
                                  "description": "JWT signing",
                                  "priority": "HIGH",
                                  "status": "IN_PROGRESS",
                                  "projectId": "%s",
                                  "assigneeId": "%s",
                                  "dueDate": "%s"
                                }
                                """.formatted(backendProjId, peterUser.getId(), LocalDate.now().plusDays(3))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/calendar/events")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Backend Sprint Planning",
                                  "date": "%s",
                                  "startTime": "10:00",
                                  "endTime": "11:00",
                                  "project": "Core API v2",
                                  "category": "meeting",
                                  "attendees": ["%s", "%s"]
                                }
                                """.formatted(LocalDate.now(), alexUser.getEmail(), peterUser.getEmail())))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/calendar/events")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Design Critique",
                                  "date": "%s",
                                  "startTime": "14:00",
                                  "endTime": "15:00",
                                  "project": "Design System",
                                  "category": "meeting",
                                  "attendees": ["%s"]
                                }
                                """.formatted(LocalDate.now(), chloeUser.getEmail())))
                .andExpect(status().isCreated());
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("Employee sees own active team(s), scoped KPIs/calendar, and gets 403 + audit log on restricted actions")
    void employeeVisibilityMultiTeamAndStrictDenialAudit() throws Exception {
        // 1 team initially (Backend Team: Alex, Peter, Mia = 3 active members)
        mockMvc.perform(get("/api/teams/visible").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canCreateTeam", is(false)))
                .andExpect(jsonPath("$.canViewAllTeamsTab", is(false)))
                .andExpect(jsonPath("$.canViewArchivedTab", is(false)))
                .andExpect(jsonPath("$.canViewSettingsTab", is(false)))
                .andExpect(jsonPath("$.summary.totalTeams", is(1)))
                .andExpect(jsonPath("$.summary.totalTeamMembers", is(3)))
                .andExpect(jsonPath("$.summary.activeProjectCount", is(1)))
                .andExpect(jsonPath("$.summary.openTasksCount", is(1)))
                .andExpect(jsonPath("$.items[*].name", contains("Backend Team")))
                .andExpect(jsonPath("$.items[0].capabilities.canEdit", is(false)))
                .andExpect(jsonPath("$.items[0].capabilities.canManageMembers", is(false)))
                .andExpect(jsonPath("$.items[0].capabilities.canArchive", is(false)))
                .andExpect(jsonPath("$.items[0].capabilities.canViewReports", is(false)));

        // Direct employee picker does not leak org directory to normal employee
        mockMvc.perform(get("/api/teams/options").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees", hasSize(0)));

        // Team calendar shows Backend Sprint Planning only
        mockMvc.perform(get("/api/teams/" + backendTeamId + "/calendar").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("Backend Sprint Planning")));

        // Enroll Peter in QA Team as well -> multi-team membership both visible, still no management rights
        mockMvc.perform(post("/api/teams/" + qaTeamId + "/members")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "members": [{"employeeId": "%s", "memberRole": "Member"}]
                                }
                                """.formatted(peterEmp.getId())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/teams/visible").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalTeams", is(2)))
                .andExpect(jsonPath("$.items[*].name", containsInAnyOrder("Backend Team", "QA Team")))
                .andExpect(jsonPath("$.items[0].capabilities.canEdit", is(false)))
                .andExpect(jsonPath("$.items[1].capabilities.canArchive", is(false)));

        // Restricted endpoints blocked + audit recorded even after 403 rollback
        mockMvc.perform(get("/api/teams/" + designTeamId).session(peterSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teams/" + backendTeamId + "/reports").session(peterSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teams/" + backendTeamId + "/members")
                        .param("status", "REMOVED")
                        .session(peterSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/teams/" + backendTeamId)
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Unauthorized change\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/teams/" + backendTeamId + "/archive")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Nope\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Rogue Squad",
                                  "description": "Unauthorized",
                                  "departmentId": "%s",
                                  "teamLeadId": "%s",
                                  "visibility": "Organization-wide"
                                }
                                """.formatted(engDeptId, peterEmp.getId())))
                .andExpect(status().isForbidden());

        var logs = auditLogRepository.findByOrganizationIdOrderByCreatedAtDesc(org.getId(), PageRequest.of(0, 50)).getContent();
        assertThat(logs).anyMatch(a -> "TEAM_VIEW_DENIED".equals(a.getAction()) && peterUser.getId().equals(a.getActorUser().getId()));
        assertThat(logs).anyMatch(a -> "TEAM_ARCHIVE_DENIED".equals(a.getAction()) && peterUser.getId().equals(a.getActorUser().getId()));
        assertThat(logs).anyMatch(a -> "TEAM_REPORTS_VIEW_DENIED".equals(a.getAction()));
    }

    @Test
    @DisplayName("Team Lead manages own team, respects INVITE_MEMBERS gate, views reports, and cannot change lead/transfer/archive")
    void teamLeadScopedManagementPermissionsAndRestrictions() throws Exception {
        mockMvc.perform(get("/api/teams/visible").session(alexSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalTeams", is(1)))
                .andExpect(jsonPath("$.canViewAllTeamsTab", is(false)))
                .andExpect(jsonPath("$.canViewArchivedTab", is(false)))
                .andExpect(jsonPath("$.canViewSettingsTab", is(true)))
                .andExpect(jsonPath("$.items[0].name", is("Backend Team")))
                .andExpect(jsonPath("$.items[0].capabilities.canEdit", is(true)))
                .andExpect(jsonPath("$.items[0].capabilities.canManageMembers", is(true)))
                .andExpect(jsonPath("$.items[0].capabilities.canViewReports", is(true)))
                .andExpect(jsonPath("$.items[0].capabilities.canChangeLead", is(false)))
                .andExpect(jsonPath("$.items[0].capabilities.canTransfer", is(false)))
                .andExpect(jsonPath("$.items[0].capabilities.canArchive", is(false)))
                .andExpect(jsonPath("$.items[0].capabilities.canEditPermissions", is(false)));

        // Team Lead edits own team description & views delivery reports
        mockMvc.perform(put("/api/teams/" + backendTeamId)
                        .session(alexSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Updated core backend delivery platform\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description", is("Updated core backend delivery platform")));

        mockMvc.perform(get("/api/teams/" + backendTeamId + "/reports").session(alexSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTasks", is(1)))
                .andExpect(jsonPath("$.memberWorkload", hasSize(3)));

        // Remove member using userId fallback works when INVITE_MEMBERS enabled, then re-add
        mockMvc.perform(delete("/api/teams/" + backendTeamId + "/members/" + miaUser.getId())
                        .session(alexSession))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/teams/" + backendTeamId + "/members")
                        .session(alexSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "members": [{"employeeId": "%s", "memberRole": "Core Contributor"}]
                                }
                                """.formatted(miaEmp.getId())))
                .andExpect(status().isOk());

        // Team Lead blocked from other team, lead reassignment, transfer, and archival
        mockMvc.perform(get("/api/teams/" + designTeamId).session(alexSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/teams/" + backendTeamId + "/lead")
                        .session(alexSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "newLeadEmployeeId": "%s",
                                  "reason": "Self promotion attempt"
                                }
                                """.formatted(peterEmp.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams/" + backendTeamId + "/department-transfers")
                        .session(alexSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetDepartmentId": "%s",
                                  "approveCrossDepartmentLead": true,
                                  "reason": "Transfer attempt"
                                }
                                """.formatted(designDeptId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/teams/" + backendTeamId + "/archive")
                        .session(alexSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Lead archive attempt\"}"))
                .andExpect(status().isForbidden());

        // Disable INVITE_MEMBERS on Backend Team -> Team Lead can no longer add/remove members nor re-enable permissions
        mockMvc.perform(put("/api/teams/" + backendTeamId + "/permissions")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "permissions": { "INVITE_MEMBERS": false }
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/teams/" + backendTeamId + "/members/" + miaEmp.getId())
                        .session(alexSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/teams/" + backendTeamId + "/permissions")
                        .session(alexSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "permissions": { "INVITE_MEMBERS": true }
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Department Head, Scoped Manager, Archived Safeguards, and Multi-Tenant Isolation behave per policy")
    void departmentHeadManagerOwnerArchiveAndTenantIsolation() throws Exception {
        // John (Dept Head Engineering): sees Backend + QA (2 teams), cannot see Design, candidates restricted to Engineering
        mockMvc.perform(get("/api/teams/visible").session(johnSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canCreateTeam", is(true)))
                .andExpect(jsonPath("$.canViewAllTeamsTab", is(true)))
                .andExpect(jsonPath("$.canViewArchivedTab", is(true)))
                .andExpect(jsonPath("$.summary.totalTeams", is(2)))
                .andExpect(jsonPath("$.items[*].name", containsInAnyOrder("Backend Team", "QA Team")))
                .andExpect(jsonPath("$.items[*].name", not(hasItem("Frontend Design Team"))));

        mockMvc.perform(get("/api/teams/options").session(johnSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees[*].name", not(hasItem("Chloe Designer"))))
                .andExpect(jsonPath("$.employees[*].name", hasItem("Peter Engineer")));

        mockMvc.perform(get("/api/teams/" + designTeamId).session(johnSession))
                .andExpect(status().isForbidden());

        // John cannot transfer team to Design without cross-department authorization
        mockMvc.perform(post("/api/teams/" + qaTeamId + "/department-transfers")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetDepartmentId": "%s",
                                  "approveCrossDepartmentLead": true
                                }
                                """.formatted(designDeptId)))
                .andExpect(status().isForbidden());

        // Maya (Scoped only to QA Team): sees ONLY QA Team
        mockMvc.perform(get("/api/teams/visible").session(managerQaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalTeams", is(1)))
                .andExpect(jsonPath("$.items[*].name", contains("QA Team")));
        mockMvc.perform(get("/api/teams/" + backendTeamId).session(managerQaSession))
                .andExpect(status().isForbidden());

        // Archive safeguard: Backend Team has active Core API v2 project -> PATCH /archive returns 409
        mockMvc.perform(patch("/api/teams/" + backendTeamId + "/archive")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Consolidation\"}"))
                .andExpect(status().isConflict());

        // QA Team has no active project -> John archives QA Team cleanly, hiding it from Lead & Employee
        mockMvc.perform(patch("/api/teams/" + qaTeamId + "/archive")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Merged into Platform\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ARCHIVED")));

        mockMvc.perform(get("/api/teams/" + qaTeamId).session(peterSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/teams/visible").param("scope", "ARCHIVED").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)));

        // Dept Head & Owner still see archived team in ARCHIVED scope
        mockMvc.perform(get("/api/teams/visible").param("scope", "ARCHIVED").session(johnSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].name", contains("QA Team")));

        // Tenant isolation: Brick Owner cannot view or access Rival Org team
        mockMvc.perform(get("/api/teams/" + otherOrgTeamId).session(ownerSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/teams/visible").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].name", not(hasItem("Secret Rival Team"))));
    }

    private UUID createDepartment(MockHttpSession session, String name, String desc, UUID headEmpId, UUID[] memberIds) throws Exception {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < memberIds.length; i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(memberIds[i]).append("\"");
        }
        sb.append("]");
        MvcResult res = mockMvc.perform(post("/api/departments")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "description": "%s",
                                  "category": "Technical",
                                  "departmentHeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "memberIds": %s
                                }
                                """.formatted(name, desc, headEmpId, sb)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(res.getResponse().getContentAsString(), "$.id"));
    }

    private UUID createTeam(MockHttpSession session, String name, UUID deptId, UUID leadEmpId, UUID[] memberIds) throws Exception {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < memberIds.length; i++) {
            if (i > 0) sb.append(",");
            sb.append("{\"employeeId\":\"").append(memberIds[i]).append("\",\"memberRole\":\"Member\"}");
        }
        sb.append("]");
        MvcResult res = mockMvc.perform(post("/api/teams")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "description": "%s workspace",
                                  "departmentId": "%s",
                                  "teamLeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "members": %s
                                }
                                """.formatted(name, name, deptId, leadEmpId, sb)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(res.getResponse().getContentAsString(), "$.id"));
    }

    private User createUser(Organization targetOrg, String email, String fullName, MembershipRole role) {
        User u = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName(fullName)
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .id(UUID.randomUUID())
                .organization(targetOrg)
                .user(u)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        return u;
    }

    private Employee createEmployee(Organization targetOrg, User u, String code, String name, String jobTitle, String roleTitle) {
        return employeeRepository.save(Employee.builder()
                .id(UUID.randomUUID())
                .organization(targetOrg)
                .user(u)
                .employeeIdNumber(code)
                .fullName(name)
                .initials(OrganizationAccessService.computeInitials(name))
                .email(u.getEmail())
                .jobTitle(jobTitle)
                .departmentName("Unassigned")
                .companyName(targetOrg.getName())
                .roleTitle(roleTitle)
                .employmentType("Full-time")
                .workLocation("Remote")
                .joiningDate(LocalDate.now())
                .status("ACTIVE")
                .build());
    }

    private MockHttpSession login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM user_permission_overrides");
        jdbcTemplate.execute("DELETE FROM manager_scope_assignments");
        jdbcTemplate.execute("DELETE FROM role_permissions");
        jdbcTemplate.execute("DELETE FROM inbox_action_history");
        jdbcTemplate.execute("DELETE FROM meeting_reschedule_requests");
        jdbcTemplate.execute("DELETE FROM meeting_reminders");
        jdbcTemplate.execute("DELETE FROM meeting_agenda_items");
        jdbcTemplate.execute("DELETE FROM meeting_attachments");
        jdbcTemplate.execute("DELETE FROM meeting_activity");
        jdbcTemplate.execute("DELETE FROM meeting_invitation_history");
        jdbcTemplate.execute("DELETE FROM meeting_comment_recipients");
        jdbcTemplate.execute("DELETE FROM meeting_comments");
        jdbcTemplate.execute("DELETE FROM meeting_mentions");
        jdbcTemplate.execute("DELETE FROM meeting_participants");
        jdbcTemplate.execute("DELETE FROM meetings");
        jdbcTemplate.execute("DELETE FROM inbox_items");
        jdbcTemplate.execute("DELETE FROM inbox_actions");
        jdbcTemplate.execute("DELETE FROM inbox_mutes");
        jdbcTemplate.execute("DELETE FROM inbox_follows");
        jdbcTemplate.execute("DELETE FROM inbox_preferences");
        jdbcTemplate.execute("DELETE FROM deadline_reminders");
        jdbcTemplate.execute("DELETE FROM user_pinned_projects");
        jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
        jdbcTemplate.execute("DELETE FROM workspace_security_policies");
        jdbcTemplate.execute("DELETE FROM workspace_integrations");
        jdbcTemplate.execute("DELETE FROM workspace_settings");
        jdbcTemplate.execute("DELETE FROM employee_shared_documents");
        jdbcTemplate.execute("DELETE FROM employee_collaborations");
        jdbcTemplate.execute("DELETE FROM employee_responsibilities");
        jdbcTemplate.execute("DELETE FROM workspace_roles");
        jdbcTemplate.execute("DELETE FROM task_linked_documents");
        jdbcTemplate.execute("DELETE FROM project_document_collaborators");
        jdbcTemplate.execute("DELETE FROM project_documents");
        jdbcTemplate.execute("DELETE FROM project_decisions");
        jdbcTemplate.execute("DELETE FROM project_specifications");
        jdbcTemplate.execute("DELETE FROM project_members");
        jdbcTemplate.execute("DELETE FROM task_subtasks");
        jdbcTemplate.execute("DELETE FROM project_activity_comments");
        jdbcTemplate.execute("DELETE FROM project_activity_reads");
        jdbcTemplate.execute("DELETE FROM project_activity_mentions");
        jdbcTemplate.execute("DELETE FROM user_project_activity_cursors");
        jdbcTemplate.execute("DELETE FROM activity_events");
        jdbcTemplate.execute("DELETE FROM tasks");
        jdbcTemplate.execute("DELETE FROM project_milestones");
        jdbcTemplate.execute("DELETE FROM attendance_records");
        jdbcTemplate.execute("DELETE FROM calendar_commitments");
        jdbcTemplate.execute("DELETE FROM calendar_needs_scheduling");
        jdbcTemplate.execute("DELETE FROM calendar_sources");
        jdbcTemplate.execute("DELETE FROM calendar_team_availability");
        jdbcTemplate.execute("DELETE FROM calendar_events");
        jdbcTemplate.execute("DELETE FROM project_team_assignments");
        jdbcTemplate.execute("DELETE FROM projects");
        jdbcTemplate.execute("DELETE FROM team_activity");
        jdbcTemplate.execute("DELETE FROM department_activity");
        jdbcTemplate.execute("DELETE FROM team_permissions");
        jdbcTemplate.execute("DELETE FROM team_lead_assignments");
        jdbcTemplate.execute("DELETE FROM team_members");
        jdbcTemplate.execute("DELETE FROM department_head_assignments");
        jdbcTemplate.execute("DELETE FROM department_members");
        jdbcTemplate.execute("DELETE FROM audit_logs");
        jdbcTemplate.execute("UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
        jdbcTemplate.execute("UPDATE employees SET reporting_manager_id = NULL, department_id = NULL");
        jdbcTemplate.execute("DELETE FROM employee_transfers");
        jdbcTemplate.execute("DELETE FROM team_transfers");
        jdbcTemplate.execute("DELETE FROM invitations");
        jdbcTemplate.execute("DELETE FROM teams");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM departments");
        jdbcTemplate.execute("DELETE FROM organization_memberships");
        jdbcTemplate.execute("DELETE FROM daily_updates");
        jdbcTemplate.execute("DELETE FROM notifications");
        jdbcTemplate.execute("DELETE FROM legal_acceptances");
        jdbcTemplate.execute("DELETE FROM user_profiles");
        jdbcTemplate.execute("DELETE FROM organization_addresses");
        jdbcTemplate.execute("DELETE FROM email_verifications");
        jdbcTemplate.execute("DELETE FROM users");
        jdbcTemplate.execute("DELETE FROM organizations");
    }
}
