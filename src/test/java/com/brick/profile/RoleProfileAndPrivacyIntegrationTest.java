package com.brick.profile;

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

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Verifies role-based profile sections, /api/profile/me, field-level privacy preferences,
 * HR confidentiality separation, and security scope boundaries.
 */
@SpringBootTest
@ActiveProfiles("test")
public class RoleProfileAndPrivacyIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;

    private User ownerUser;
    private User hrUser;
    private User managerUser;
    private User johnUser;
    private User sarahUser;
    private User alexUser;
    private User peterUser;
    private User robertUser;

    private Employee johnEmp;
    private Employee sarahEmp;
    private Employee alexEmp;
    private Employee peterEmp;
    private Employee robertEmp;

    private UUID devDeptId;
    private UUID designDeptId;
    private UUID designProjectId;

    private MockHttpSession ownerSession;
    private MockHttpSession hrSession;
    private MockHttpSession managerSession;
    private MockHttpSession johnSession;
    private MockHttpSession alexSession;
    private MockHttpSession peterSession;
    private MockHttpSession robertSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").with(csrf()))
                .build();
        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Brick Profile Corp")
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerUser = createUser("owner.p@brick.test", "Olivia Owner", MembershipRole.OWNER);
        hrUser = createUser("harper.hr@brick.test", "Harper HR", MembershipRole.MEMBER);
        managerUser = createUser("maya.p@brick.test", "Maya Manager", MembershipRole.MANAGER);
        johnUser = createUser("john.p@brick.test", "John Head", MembershipRole.MEMBER);
        sarahUser = createUser("sarah.p@brick.test", "Sarah Head", MembershipRole.MEMBER);
        alexUser = createUser("alex.p@brick.test", "Alex Lead", MembershipRole.MEMBER);
        peterUser = createUser("peter.p@brick.test", "Peter Dev", MembershipRole.MEMBER);
        robertUser = createUser("robert.p@brick.test", "Robert Peer", MembershipRole.MEMBER);

        createEmp(ownerUser, "PR-01", "CEO", "Owner");
        createEmp(hrUser, "PR-02", "HR Manager", "HR");
        Employee mgrEmp = createEmp(managerUser, "PR-03", "Engineering Delivery Manager", "Manager");
        johnEmp = createEmp(johnUser, "PR-04", "VP Engineering", "Employee");
        sarahEmp = createEmp(sarahUser, "PR-05", "VP Design", "Employee");
        alexEmp = createEmp(alexUser, "PR-06", "Backend Lead", "Employee");
        peterEmp = createEmp(peterUser, "PR-07", "Software Engineer", "Employee");
        robertEmp = createEmp(robertUser, "PR-08", "API Engineer", "Employee");

        ownerSession = login("owner.p@brick.test");
        hrSession = login("harper.hr@brick.test");
        managerSession = login("maya.p@brick.test");
        johnSession = login("john.p@brick.test");
        alexSession = login("alex.p@brick.test");
        peterSession = login("peter.p@brick.test");
        robertSession = login("robert.p@brick.test");

        devDeptId = createDept("Development", johnEmp.getId(), new UUID[]{alexEmp.getId(), peterEmp.getId(), robertEmp.getId(), mgrEmp.getId()});
        designDeptId = createDept("Design", sarahEmp.getId(), new UUID[]{});

        createTeam("Backend Team", devDeptId, alexEmp.getId(), new UUID[]{peterEmp.getId(), robertEmp.getId()});
        UUID designTeamId = createTeam("Design Studio", designDeptId, sarahEmp.getId(), new UUID[]{});

        // Scope Maya strictly to Development Department
        mockMvc.perform(post("/api/settings/manager-scopes")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "scopeType": "DEPARTMENT",
                                  "targetId": "%s",
                                  "canManageWork": true,
                                  "canApproveRequests": true,
                                  "canViewAttendance": false
                                }
                                """.formatted(managerUser.getId(), devDeptId)))
                .andExpect(status().isCreated());

        // Confidential Design Project (HR should NOT automatically gain access)
        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Secret Design Launch",
                                  "description": "Confidential project",
                                  "departmentId": "%s",
                                  "teamId": "%s",
                                  "ownerId": "%s"
                                }
                                """.formatted(designDeptId, designTeamId, sarahUser.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        designProjectId = UUID.fromString(JsonPath.read(projRes.getResponse().getContentAsString(), "$.id"));
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("GET /api/profile/me and role-context tabs dynamically scope by operational role")
    void roleBasedProfileTabsAndContextEndpoints() throws Exception {
        // 1. Employee
        mockMvc.perform(get("/api/profile/me").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operationalRole", is("EMPLOYEE")))
                .andExpect(jsonPath("$.data.operationalRoleLabel", is("Employee")))
                .andExpect(jsonPath("$.data.tabs.showMyTeamTab", is(true)))
                .andExpect(jsonPath("$.data.tabs.canManageMyTeam", is(false)))
                .andExpect(jsonPath("$.data.tabs.showMyDepartmentTab", is(false)))
                .andExpect(jsonPath("$.data.tabs.showOrganizationPerformanceTab", is(false)))
                .andExpect(jsonPath("$.data.tabs.showHrTab", is(false)))
                .andExpect(jsonPath("$.data.workSummary.averageTaskCompletionLabel", is("Insufficient data")));

        mockMvc.perform(get("/api/profile/me/department").session(peterSession)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/profile/me/organization").session(peterSession)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/profile/me/hr").session(peterSession)).andExpect(status().isForbidden());

        // 2. Team Lead
        mockMvc.perform(get("/api/profile/me").session(alexSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operationalRole", is("TEAM_LEAD")))
                .andExpect(jsonPath("$.data.tabs.canManageMyTeam", is(true)))
                .andExpect(jsonPath("$.data.tabs.showMyDepartmentTab", is(false)))
                .andExpect(jsonPath("$.data.tabs.showOrganizationPerformanceTab", is(false)))
                .andExpect(jsonPath("$.data.tabs.showHrTab", is(false)));

        mockMvc.perform(get("/api/profile/me/team").session(alexSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.teamCount", is(1)))
                .andExpect(jsonPath("$.data.teams[0].teamName", is("Backend Team")))
                .andExpect(jsonPath("$.data.teams[0].memberWorkload", hasSize(3)));
        mockMvc.perform(get("/api/profile/me/department").session(alexSession)).andExpect(status().isForbidden());

        // 3. Department Head
        mockMvc.perform(get("/api/profile/me").session(johnSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operationalRole", is("DEPARTMENT_HEAD")))
                .andExpect(jsonPath("$.data.tabs.showMyDepartmentTab", is(true)))
                .andExpect(jsonPath("$.data.tabs.showOrganizationPerformanceTab", is(false)));

        mockMvc.perform(get("/api/profile/me/department").session(johnSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.departmentsCount", is(1)))
                .andExpect(jsonPath("$.data.departments[0].departmentName", is("Development")));
        mockMvc.perform(get("/api/profile/me/organization").session(johnSession)).andExpect(status().isForbidden());

        // 4. Scoped Manager
        mockMvc.perform(get("/api/profile/me/organization").session(managerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orgWide", is(false)))
                .andExpect(jsonPath("$.data.departmentsCount", is(1)));

        // 5. Business Unit Owner
        mockMvc.perform(get("/api/profile/me").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operationalRole", is("OWNER")))
                .andExpect(jsonPath("$.data.tabs.showOrganizationPerformanceTab", is(true)))
                .andExpect(jsonPath("$.data.tabs.showHrTab", is(true)));
        mockMvc.perform(get("/api/profile/me/organization").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orgWide", is(true)))
                .andExpect(jsonPath("$.data.departmentsCount", is(2)));

        // 6. HR / Operations sees HR data, NOT confidential project details
        mockMvc.perform(get("/api/profile/me").session(hrSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operationalRole", is("HR")))
                .andExpect(jsonPath("$.data.tabs.showHrTab", is(true)));
        mockMvc.perform(get("/api/profile/me/hr").session(hrSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeEmployeesCount", greaterThanOrEqualTo(8)));
        mockMvc.perform(get("/api/projects/" + designProjectId + "/overview").session(hrSession))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Enforces field-level privacy preferences across Self, Teammate, Owner, and HR viewers")
    void enforcesFieldLevelPrivacySettingsAcrossViewers() throws Exception {
        // Peter populates personal + sensitive details
        mockMvc.perform(put("/api/me/profile")
                        .session(peterSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName": "Peter Dev",
                                  "phoneNumber": "+1-555-0199",
                                  "bio": "Backend microservices engineer",
                                  "dateOfBirth": "1995-05-12",
                                  "address": {
                                    "streetAddress": "42 Oak St",
                                    "city": "Austin",
                                    "country": "USA"
                                  },
                                  "emergencyContact": {
                                    "contactName": "Jane Dev",
                                    "relationship": "Spouse",
                                    "phoneNumber": "+1-555-0144"
                                  }
                                }
                                """))
                .andExpect(status().isOk());

        // Teammate Robert: sees bio (ORGANIZATION), NOT private DOB/address/emergency/phone/workSummary
        mockMvc.perform(get("/api/employees/" + peterEmp.getId() + "/profile").session(robertSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerRelationship", is("Teammate")))
                .andExpect(jsonPath("$.profile.detailedBio", is("Backend microservices engineer")))
                .andExpect(jsonPath("$.profile.phone").value(nullValue()))
                .andExpect(jsonPath("$.profile.dateOfBirth").value(nullValue()))
                .andExpect(jsonPath("$.profile.addressSummary").value(nullValue()))
                .andExpect(jsonPath("$.profile.emergencyContactSummary").value(nullValue()))
                .andExpect(jsonPath("$.workSummary").value(nullValue()));

        // Business Unit Owner: still cannot read PRIVATE DOB/Address or HR_ONLY Emergency Contact
        mockMvc.perform(get("/api/employees/" + peterEmp.getId() + "/profile").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerRelationship", is("Business Unit Owner")))
                .andExpect(jsonPath("$.profile.phone", is("+1-555-0199")))
                .andExpect(jsonPath("$.profile.dateOfBirth").value(nullValue()))
                .andExpect(jsonPath("$.profile.addressSummary").value(nullValue()))
                .andExpect(jsonPath("$.profile.emergencyContactSummary").value(nullValue()))
                .andExpect(jsonPath("$.workSummary.totalTasks", is(0)));

        // HR Viewer: sees HR_ONLY emergencyContactSummary, still blocked from PRIVATE DOB
        mockMvc.perform(get("/api/employees/" + peterEmp.getId() + "/profile").session(hrSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerRelationship", is("HR / Operations")))
                .andExpect(jsonPath("$.profile.emergencyContactSummary", containsString("Jane Dev")))
                .andExpect(jsonPath("$.profile.dateOfBirth").value(nullValue()));

        // Peter cannot widen DOB visibility to ORGANIZATION (policy safeguard -> 400)
        mockMvc.perform(put("/api/profile/me/privacy")
                        .session(peterSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dateOfBirthVisibility\":\"ORGANIZATION\"}"))
                .andExpect(status().isBadRequest());

        // Peter tightens bio & phone to PRIVATE, shares DOB as HR_ONLY
        mockMvc.perform(put("/api/profile/me/privacy")
                        .session(peterSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phoneVisibility": "PRIVATE",
                                  "bioVisibility": "PRIVATE",
                                  "dateOfBirthVisibility": "HR_ONLY"
                                }
                                """))
                .andExpect(status().isOk());

        // Owner now loses phone & bio due to Peter's privacy tightening; HR gains DOB
        mockMvc.perform(get("/api/employees/" + peterEmp.getId() + "/profile").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.phone").value(nullValue()))
                .andExpect(jsonPath("$.profile.detailedBio").value(nullValue()));

        mockMvc.perform(get("/api/employees/" + peterEmp.getId() + "/profile").session(hrSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.dateOfBirth", is("1995-05-12")));
    }

    private UUID createDept(String name, UUID headEmpId, UUID[] memberIds) throws Exception {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < memberIds.length; i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(memberIds[i]).append("\"");
        }
        sb.append("]");
        MvcResult res = mockMvc.perform(post("/api/departments")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "description": "%s department",
                                  "departmentHeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "memberIds": %s
                                }
                                """.formatted(name, name, headEmpId, sb)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(res.getResponse().getContentAsString(), "$.id"));
    }

    private UUID createTeam(String name, UUID deptId, UUID leadEmpId, UUID[] memberIds) throws Exception {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < memberIds.length; i++) {
            if (i > 0) sb.append(",");
            sb.append("{\"employeeId\":\"").append(memberIds[i]).append("\",\"memberRole\":\"Member\"}");
        }
        sb.append("]");
        MvcResult res = mockMvc.perform(post("/api/teams")
                        .session(ownerSession)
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

    private User createUser(String email, String fullName, MembershipRole role) {
        User u = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName(fullName)
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(u)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        return u;
    }

    private Employee createEmp(User u, String code, String title, String roleTitle) {
        return employeeRepository.save(Employee.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(u)
                .employeeIdNumber(code)
                .fullName(u.getFullName())
                .initials(OrganizationAccessService.computeInitials(u.getFullName()))
                .email(u.getEmail())
                .jobTitle(title)
                .departmentName("Unassigned")
                .companyName(org.getName())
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
        jdbcTemplate.execute("DELETE FROM employee_privacy_settings");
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
