package com.brick.workspace;

import com.brick.activity.entity.AuditLog;
import com.brick.activity.repository.AuditLogRepository;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentMemberRepository;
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
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.entity.ProjectTeamAssignment;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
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

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class WorkspaceOverviewIntegrationTest {

        @Autowired
        private WebApplicationContext context;

        private MockMvc mockMvc;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private OrganizationRepository organizationRepository;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private OrganizationMembershipRepository membershipRepository;

        @Autowired
        private EmployeeRepository employeeRepository;

        @Autowired
        private DepartmentRepository departmentRepository;

        @Autowired
        private DepartmentMemberRepository departmentMemberRepository;

        @Autowired
        private TeamRepository teamRepository;

        @Autowired
        private TeamMemberRepository teamMemberRepository;

        @Autowired
        private ProjectRepository projectRepository;

        @Autowired
        private ProjectTeamAssignmentRepository projectTeamAssignmentRepository;

        @Autowired
        private AuditLogRepository auditLogRepository;

        @Autowired
        private PasswordEncoder passwordEncoder;

        private Organization orgMain;
        private Organization orgEmpty;
        private Organization orgAlien;

        private User ownerUser;
        private User deptHeadUser;
        private User teamLeadUser;
        private User memberUser;
        private User alienUser;

        private Department deptEng;
        private Department deptDesign;
        private Team teamFrontend;
        private Team teamBackend;

        private Employee empHead;
        private Employee empLead;
        private Employee empMultiTeam;
        private Employee empDesign;

        private MockHttpSession ownerSession;
        private MockHttpSession emptyOrgSession;
        private MockHttpSession managerSession;
        private MockHttpSession deptHeadSession;
        private MockHttpSession teamLeadSession;
        private MockHttpSession memberSession;

        @BeforeEach
        void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(SecurityMockMvcConfigurers.springSecurity())
                                .build();

                jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
                jdbcTemplate.execute("DELETE FROM workspace_security_policies");
                jdbcTemplate.execute("DELETE FROM workspace_integrations");
                jdbcTemplate.execute("DELETE FROM workspace_settings");
                jdbcTemplate.execute("DELETE FROM employee_shared_documents");
                jdbcTemplate.execute("DELETE FROM employee_collaborations");
                jdbcTemplate.execute("DELETE FROM employee_responsibilities");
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
                jdbcTemplate.execute("DELETE FROM workspace_roles");
                jdbcTemplate.execute("DELETE FROM notifications");
                jdbcTemplate.execute("DELETE FROM daily_updates");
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
                jdbcTemplate.execute(
                                "UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
                jdbcTemplate.execute("UPDATE employees SET department_id = NULL");
                jdbcTemplate.execute("DELETE FROM employee_transfers");
                jdbcTemplate.execute("DELETE FROM team_transfers");
                jdbcTemplate.execute("DELETE FROM invitations");
                jdbcTemplate.execute("DELETE FROM teams");
                jdbcTemplate.execute("DELETE FROM employees");
                jdbcTemplate.execute("DELETE FROM departments");
                jdbcTemplate.execute("DELETE FROM organization_memberships");
                jdbcTemplate.execute("DELETE FROM legal_acceptances");
                jdbcTemplate.execute("DELETE FROM user_profiles");
                jdbcTemplate.execute("DELETE FROM users");
                jdbcTemplate.execute("DELETE FROM organizations");

                orgMain = saveOrg("Acme Workspace", OrganizationStatus.ACTIVE);
                orgEmpty = saveOrg("Fresh Org", OrganizationStatus.ACTIVE);
                orgAlien = saveOrg("Alien Org", OrganizationStatus.ACTIVE);

                ownerUser = createUserWithMembership(orgMain, "owner@acme.test", "Olivia Owner", MembershipRole.OWNER);
                // Owner also has active membership in orgEmpty to test authorized cross-org
                // switching
                membershipRepository.save(OrganizationMembership.builder()
                                .id(UUID.randomUUID()).organization(orgEmpty).user(ownerUser)
                                .role(MembershipRole.OWNER).status(MembershipStatus.ACTIVE).build());

                createUserWithMembership(orgEmpty, "fresh@empty.test", "Fresh Owner", MembershipRole.OWNER);
                createUserWithMembership(orgMain, "manager@acme.test", "Maya Manager", MembershipRole.MANAGER);
                deptHeadUser = createUserWithMembership(orgMain, "head@acme.test", "Henry Head", MembershipRole.MEMBER);
                teamLeadUser = createUserWithMembership(orgMain, "lead@acme.test", "Liam Lead", MembershipRole.MEMBER);
                memberUser = createUserWithMembership(orgMain, "member@acme.test", "Mia Member", MembershipRole.MEMBER);
                alienUser = createUserWithMembership(orgAlien, "alien@alien.test", "Alan Alien", MembershipRole.OWNER);

                deptEng = departmentRepository.save(Department.builder()
                                .id(UUID.randomUUID()).organization(orgMain).departmentCode("DEPT-ENG-01")
                                .name("Engineering").description("Core engineering").category("Technical")
                                .visibility("ORGANIZATION_WIDE").status("ACTIVE").createdBy(ownerUser).build());
                deptDesign = departmentRepository.save(Department.builder()
                                .id(UUID.randomUUID()).organization(orgMain).departmentCode("DEPT-DES-01")
                                .name("Design").description("Design systems").category("Creative")
                                .visibility("ORGANIZATION_WIDE").status("ACTIVE").createdBy(ownerUser).build());
                // Archived dept excluded from active totals
                departmentRepository.save(Department.builder()
                                .id(UUID.randomUUID()).organization(orgMain).departmentCode("DEPT-OLD-01")
                                .name("Legacy Ops").description("Archived dept").category("Operations")
                                .visibility("ORGANIZATION_WIDE").status("ARCHIVED").createdBy(ownerUser).build());

                empHead = saveEmployee(orgMain, deptHeadUser, "EMP-01", "Henry Head", "head@acme.test",
                                "VP Engineering", deptEng, "ACTIVE");
                empLead = saveEmployee(orgMain, teamLeadUser, "EMP-02", "Liam Lead", "lead@acme.test", "Frontend Lead",
                                deptEng, "ACTIVE");
                empMultiTeam = saveEmployee(orgMain, memberUser, "EMP-03", "Mia Member", "member@acme.test",
                                "Fullstack Dev", deptEng, "ACTIVE");
                empDesign = saveEmployee(orgMain, null, "EMP-04", "Dana Designer", "dana@acme.test", "Product Designer",
                                deptDesign, "ACTIVE");
                saveEmployee(orgMain, null, "EMP-05", "Una Unassigned", "una@acme.test", "Analyst", null, "ACTIVE");
                // Non-active employee should NOT count as active workforce
                saveEmployee(orgMain, null, "EMP-06", "Invitee Pending", "pending@acme.test", "QA", deptEng, "INVITED");

                // Alien employee in another org must never leak into orgMain
                saveEmployee(orgAlien, alienUser, "EMP-99", "Alan Alien", "alien@alien.test", "Alien Owner", null,
                                "ACTIVE");

                deptEng.setHeadEmployee(empHead);
                deptEng.setDepartmentHead(deptHeadUser);
                departmentRepository.save(deptEng);
                // Leave deptDesign without a head to trigger Needs Attention

                saveDeptMember(orgMain, deptEng, empHead, "Department Head");
                saveDeptMember(orgMain, deptEng, empLead, "Member");
                saveDeptMember(orgMain, deptEng, empMultiTeam, "Member");
                saveDeptMember(orgMain, deptDesign, empDesign, "Designer");

                teamFrontend = teamRepository.save(Team.builder()
                                .id(UUID.randomUUID()).organization(orgMain).department(deptEng)
                                .name("Frontend Team").code("TEAM-FE-01").description("Frontend UI")
                                .category("Development").status("ACTIVE").teamLead(empLead)
                                .visibility("ORGANIZATION_WIDE").createdBy(ownerUser).build());
                teamBackend = teamRepository.save(Team.builder()
                                .id(UUID.randomUUID()).organization(orgMain).department(deptEng)
                                .name("Backend Team").code("TEAM-BE-01").description("Backend APIs")
                                .category("Development").status("ACTIVE").teamLead(empHead)
                                .visibility("ORGANIZATION_WIDE").createdBy(ownerUser).build());
                // Archived team must not count toward active teams
                teamRepository.save(Team.builder()
                                .id(UUID.randomUUID()).organization(orgMain).department(deptEng)
                                .name("Old Team").code("TEAM-OLD-01").description("Archived")
                                .category("Development").status("ARCHIVED").teamLead(empHead)
                                .visibility("ORGANIZATION_WIDE").createdBy(ownerUser).build());

                // Add empMultiTeam to BOTH teams -> 2 team memberships, 1 distinct employee
                saveTeamMember(orgMain, teamFrontend, empLead, "Team Lead");
                saveTeamMember(orgMain, teamFrontend, empMultiTeam, "Frontend Engineer");
                saveTeamMember(orgMain, teamBackend, empHead, "Team Lead");
                saveTeamMember(orgMain, teamBackend, empMultiTeam, "Backend Engineer");

                Project activeProj = projectRepository.save(Project.builder()
                                .id(UUID.randomUUID()).organization(orgMain).name("Design System 2.0")
                                .status(ProjectStatus.ACTIVE).owner(ownerUser).departmentId(deptEng.getId())
                                .teamId(teamFrontend.getId()).build());
                projectRepository.save(Project.builder()
                                .id(UUID.randomUUID()).organization(orgMain).name("Completed Migration")
                                .status(ProjectStatus.COMPLETED).owner(ownerUser).build());
                projectTeamAssignmentRepository.save(ProjectTeamAssignment.builder()
                                .id(UUID.randomUUID()).organization(orgMain).project(activeProj)
                                .team(teamFrontend).assignedBy(ownerUser).build());

                Instant now = Instant.now();

                // 2 Audit logs: one recent (within 7d), one old (45d ago)
                AuditLog recentLog = auditLogRepository.save(AuditLog.builder()
                                .id(UUID.randomUUID()).organization(orgMain).actorUser(ownerUser)
                                .actorEmail("owner@acme.test").actorRole("OWNER").action("DEPARTMENT_CREATED")
                                .entityType("DEPARTMENT").entityId(deptEng.getId()).reason("Created Engineering")
                                .build());
                AuditLog oldLog = auditLogRepository.save(AuditLog.builder()
                                .id(UUID.randomUUID()).organization(orgMain).actorUser(ownerUser)
                                .actorEmail("owner@acme.test").actorRole("OWNER").action("TEAM_CREATED")
                                .entityType("TEAM").entityId(teamBackend.getId()).reason("Historical team creation")
                                .build());
                jdbcTemplate.update("UPDATE audit_logs SET created_at = ? WHERE id = ?",
                                java.sql.Timestamp.from(now.minus(45, ChronoUnit.DAYS)), oldLog.getId());
                jdbcTemplate.update("UPDATE audit_logs SET created_at = ? WHERE id = ?",
                                java.sql.Timestamp.from(now.minus(1, ChronoUnit.DAYS)), recentLog.getId());

                ownerSession = loginAs("owner@acme.test", "password123");
                emptyOrgSession = loginAs("fresh@empty.test", "password123");
                managerSession = loginAs("manager@acme.test", "password123");
                deptHeadSession = loginAs("head@acme.test", "password123");
                teamLeadSession = loginAs("lead@acme.test", "password123");
                memberSession = loginAs("member@acme.test", "password123");
        }

        @Test
        @DisplayName("Empty organization returns zero counts, zero attention items, and active setup capabilities")
        void emptyOrganizationOverview() throws Exception {
                mockMvc.perform(get("/api/workspace/overview").session(emptyOrgSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.organization.name").value("Fresh Org"))
                                .andExpect(jsonPath("$.summary.totalEmployees").value(0))
                                .andExpect(jsonPath("$.summary.activeDepartments").value(0))
                                .andExpect(jsonPath("$.summary.activeTeams").value(0))
                                .andExpect(jsonPath("$.summary.activeProjects").value(0))
                                .andExpect(jsonPath("$.summary.pendingInvitations").value(0))
                                .andExpect(jsonPath("$.departments", hasSize(0)))
                                .andExpect(jsonPath("$.teams", hasSize(0)))
                                .andExpect(jsonPath("$.attentionItems", hasSize(0)))
                                .andExpect(jsonPath("$.permissions.canCreateDepartment").value(true))
                                .andExpect(jsonPath("$.permissions.canInviteEmployee").value(true));
        }

        @Test
        @DisplayName("Deduplicates multi-team employees, isolates organizations, and computes exact distribution and pending invites")
        void countsMultiTeamDeduplicationAndDistribution() throws Exception {
                // orgMain active employees = 5 (empHead, empLead, empMultiTeam, empDesign,
                // empUnassigned) -> INVITED EMP-06 & Alien excluded
                // activeDepartments = 2 (deptEng, deptDesign) -> ARCHIVED Legacy Ops excluded
                // activeTeams = 2 (teamFrontend, teamBackend) -> ARCHIVED Old Team excluded
                // deptEng has 3 employees (75%), deptDesign has 1 employee (25%) -> adds to
                // 100%
                // teamMemberships = 4 (2 in Frontend, 2 in Backend), multiTeamEmployees = 1
                // (empMultiTeam)
                mockMvc.perform(get("/api/workspace/overview").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.summary.totalEmployees").value(5))
                                .andExpect(jsonPath("$.summary.activeEmployees").value(5))
                                .andExpect(jsonPath("$.summary.totalDepartments").value(3))
                                .andExpect(jsonPath("$.summary.activeDepartments").value(2))
                                .andExpect(jsonPath("$.summary.totalTeams").value(3))
                                .andExpect(jsonPath("$.summary.activeTeams").value(2))
                                .andExpect(jsonPath("$.summary.activeProjects").value(1))
                                .andExpect(jsonPath("$.summary.unassignedEmployees").value(1))
                                .andExpect(jsonPath("$.summary.pendingInvitations").value(0))
                                .andExpect(jsonPath("$.summary.expiringInvitations").value(0))
                                .andExpect(jsonPath("$.summary.assignedDepartmentEmployees").value(4))
                                .andExpect(jsonPath("$.summary.totalTeamMemberships").value(4))
                                .andExpect(jsonPath("$.summary.multiTeamEmployees").value(1))
                                .andExpect(jsonPath("$.departmentDistribution[0].departmentName").value("Engineering"))
                                .andExpect(jsonPath("$.departmentDistribution[0].employeeCount").value(3))
                                .andExpect(jsonPath("$.departmentDistribution[0].sharePercent").value(75.0))
                                .andExpect(jsonPath("$.departmentDistribution[1].departmentName").value("Design"))
                                .andExpect(jsonPath("$.departmentDistribution[1].employeeCount").value(1))
                                .andExpect(jsonPath("$.departmentDistribution[1].sharePercent").value(25.0))
                                .andExpect(jsonPath("$.unassignedEmployees", hasSize(1)))
                                .andExpect(jsonPath("$.unassignedEmployees[0].fullName").value("Una Unassigned"))
                                .andExpect(jsonPath("$.attentionItems[*].key",
                                                hasItems("unassigned-employees", "departments-without-head",
                                                                "departments-without-teams")));

                // Structure endpoint preserves distinct employee count vs total memberships
                mockMvc.perform(get("/api/workspace/structure").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.distinctEmployeesInTree").value(3))
                                .andExpect(jsonPath("$.totalTeamMembershipsInTree").value(4));
        }

        @Test
        @DisplayName("Date range filters activity without altering lifetime totals")
        void dateRangeDoesNotAlterLifetimeTotals() throws Exception {
                mockMvc.perform(get("/api/workspace/overview").param("range", "7d").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.summary.totalEmployees").value(5))
                                .andExpect(jsonPath("$.summary.activeDepartments").value(2))
                                .andExpect(jsonPath("$.summary.activityChangesInRange").value(1))
                                .andExpect(jsonPath("$.recentActivity", hasSize(1)));

                mockMvc.perform(get("/api/workspace/overview").param("range", "all").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.summary.totalEmployees").value(5))
                                .andExpect(jsonPath("$.summary.activityChangesInRange").value(2))
                                .andExpect(jsonPath("$.recentActivity", hasSize(2)));
        }

        @Test
        @DisplayName("Supports authorized cross-organization switch and blocks unauthorized organizationId")
        void crossOrganizationAccessIsolation() throws Exception {
                mockMvc.perform(get("/api/workspace/overview")
                                .param("organizationId", orgEmpty.getId().toString())
                                .session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.organization.name").value("Fresh Org"))
                                .andExpect(jsonPath("$.summary.totalEmployees").value(0));

                mockMvc.perform(get("/api/workspace/overview")
                                .param("organizationId", orgAlien.getId().toString())
                                .session(ownerSession))
                                .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Scopes visibility and permissions accurately for Manager, Department Head, Team Lead, Member, and Suspended Org")
        void roleAndLeadershipPermissionScoping() throws Exception {
                // Manager sees authorized org data but cannot invite employees or create
                // departments by default
                mockMvc.perform(get("/api/workspace/overview").session(managerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.permissions.effectiveRoleLabel").value("MANAGER"))
                                .andExpect(jsonPath("$.permissions.canCreateDepartment").value(false))
                                .andExpect(jsonPath("$.permissions.canInviteEmployee").value(false))
                                .andExpect(jsonPath("$.permissions.canViewPendingInvitations").value(false));

                // Department Head (Henry Head -> deptEng) is scoped to Engineering only and
                // never sees org-wide unassigned or invitations
                mockMvc.perform(get("/api/workspace/overview").session(deptHeadSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.permissions.effectiveRoleLabel").value("DEPARTMENT_HEAD"))
                                .andExpect(jsonPath("$.permissions.statisticsScope").value("DEPARTMENT"))
                                .andExpect(jsonPath("$.permissions.canViewUnassignedEmployees").value(false))
                                .andExpect(jsonPath("$.permissions.canViewPendingInvitations").value(false))
                                .andExpect(jsonPath("$.unassignedEmployees", hasSize(0)))
                                .andExpect(jsonPath("$.departments", hasSize(1)))
                                .andExpect(jsonPath("$.departments[0].name").value("Engineering"));

                // Team Lead (Liam Lead -> teamFrontend) is scoped to TEAM and never sees
                // org-wide unassigned/invitations
                mockMvc.perform(get("/api/workspace/overview").session(teamLeadSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.permissions.effectiveRoleLabel").value("TEAM_LEAD"))
                                .andExpect(jsonPath("$.permissions.statisticsScope").value("TEAM"))
                                .andExpect(jsonPath("$.permissions.canViewUnassignedEmployees").value(false))
                                .andExpect(jsonPath("$.teams[0].name").value("Frontend Team"));

                // Plain Member gets LIMITED scope and empty attention/unassigned lists, plus
                // Team Lead & Dept Head leadership contacts
                mockMvc.perform(get("/api/workspace/overview").session(memberSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.permissions.effectiveRoleLabel").value("MEMBER"))
                                .andExpect(jsonPath("$.permissions.statisticsScope").value("LIMITED"))
                                .andExpect(jsonPath("$.attentionItems", hasSize(0)))
                                .andExpect(jsonPath("$.unassignedEmployees", hasSize(0)))
                                .andExpect(jsonPath("$.leadership[?(@.roleLabel=='Team Lead')].fullName")
                                                .value(hasItem("Liam Lead")))
                                .andExpect(jsonPath("$.leadership[?(@.roleLabel=='Department Head')].fullName")
                                                .value(hasItem("Henry Head")));

                mockMvc.perform(get("/api/workspace/structure").session(memberSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.departments[0].headName").value("Henry Head"))
                                .andExpect(jsonPath("$.departments[0].headEmail").value(notNullValue()))
                                .andExpect(jsonPath("$.departments[0].teams[?(@.teamLeadName=='Liam Lead')].teamLeadEmail")
                                                .value(hasItem(notNullValue())));

                // Suspended organization disables all management mutation permissions even for
                // Owner
                orgMain.setStatus(OrganizationStatus.SUSPENDED);
                organizationRepository.save(orgMain);
                mockMvc.perform(get("/api/workspace/permissions").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.organizationArchived").value(true))
                                .andExpect(jsonPath("$.canCreateDepartment").value(false))
                                .andExpect(jsonPath("$.canCreateTeam").value(false))
                                .andExpect(jsonPath("$.canInviteEmployee").value(false))
                                .andExpect(jsonPath("$.canAssignDepartment").value(false));
        }

        private Organization saveOrg(String name, OrganizationStatus status) {
                return organizationRepository.save(Organization.builder()
                                .id(UUID.randomUUID()).name(name).status(status).build());
        }

        private User createUserWithMembership(Organization org, String email, String fullName, MembershipRole role) {
                User u = userRepository.save(User.builder()
                                .id(UUID.randomUUID())
                                .email(email)
                                .fullName(fullName)
                                .passwordHash(passwordEncoder.encode("password123"))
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

        private Employee saveEmployee(Organization org, User user, String code, String name, String email,
                        String jobTitle, Department dept, String status) {
                return employeeRepository.save(Employee.builder()
                                .id(UUID.randomUUID())
                                .organization(org)
                                .user(user)
                                .employeeIdNumber(code)
                                .fullName(name)
                                .initials("EM")
                                .email(email)
                                .jobTitle(jobTitle)
                                .department(dept)
                                .departmentName(dept != null ? dept.getName() : "Unassigned")
                                .companyName(org.getName())
                                .roleTitle(jobTitle)
                                .employmentType("Full-time")
                                .joiningDate(LocalDate.now())
                                .status(status)
                                .build());
        }

        private void saveDeptMember(Organization org, Department dept, Employee emp, String role) {
                departmentMemberRepository.save(DepartmentMember.builder()
                                .id(UUID.randomUUID()).organization(org).department(dept).employee(emp)
                                .departmentRole(role).membershipStatus("ACTIVE").primary(true).build());
        }

        private void saveTeamMember(Organization org, Team team, Employee emp, String role) {
                teamMemberRepository.save(TeamMember.builder()
                                .id(UUID.randomUUID()).organization(org).team(team).employee(emp)
                                .memberRole(role).status("ACTIVE").joinedDate(LocalDate.now()).build());
        }

        private MockHttpSession loginAs(String email, String password) throws Exception {
                MvcResult res = mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                                .andExpect(status().isOk())
                                .andReturn();
                return (MockHttpSession) res.getRequest().getSession(false);
        }
}
