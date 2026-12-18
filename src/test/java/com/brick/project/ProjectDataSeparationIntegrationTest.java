package com.brick.project;

import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateStatus;
import com.brick.dailyupdate.repository.DailyUpdateRepository;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.*;
import com.brick.project.repository.*;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamLeadAssignment;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class ProjectDataSeparationIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DepartmentMemberRepository departmentMemberRepository;
    @Autowired private DepartmentHeadAssignmentRepository deptHeadAssignmentRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private TeamMemberRepository teamMemberRepository;
    @Autowired private TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private ProjectDocumentRepository projectDocumentRepository;
    @Autowired private DailyUpdateRepository dailyUpdateRepository;

    private MockMvc mockMvc;

    private Organization org;
    private Department engDept;
    private Team teamBackendA;
    private Team teamFrontendB;
    private Team teamQaC;
    private Team archivedTeam;

    private User ownerUser;
    private User adminUser;
    private User engHeadUser;
    private User backendLeadUser;
    private User backendEmpUser;
    private User frontendLeadUser;
    private User frontendEmpUser;
    private User multiTeamEmpUser;

    private Employee backendEmp;

    private Project projectBackendA;
    private Project projectFrontendB;

    private Task backendTask1;
    private ProjectDocument backendDoc1;

    private MockHttpSession ownerSession;
    private MockHttpSession adminSession;
    private MockHttpSession engHeadSession;
    private MockHttpSession backendLeadSession;
    private MockHttpSession backendEmpSession;
    private MockHttpSession frontendLeadSession;
    private MockHttpSession frontendEmpSession;
    private MockHttpSession multiTeamSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("BRICK Isolation HQ")
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerUser = createUser("owner@brick.test", "Olivia Owner", MembershipRole.OWNER);
        adminUser = createUser("admin@brick.test", "Adam Admin", MembershipRole.ADMIN);
        engHeadUser = createUser("john.head@brick.test", "John Carter", MembershipRole.MEMBER);
        backendLeadUser = createUser("alex.lead@brick.test", "Alex Rivera", MembershipRole.MEMBER);
        backendEmpUser = createUser("bob.dev@brick.test", "Bob Backend", MembershipRole.MEMBER);
        frontendLeadUser = createUser("sarah.lead@brick.test", "Sarah Miller", MembershipRole.MEMBER);
        frontendEmpUser = createUser("fiona.ui@brick.test", "Fiona Frontend", MembershipRole.MEMBER);
        multiTeamEmpUser = createUser("emma.multi@brick.test", "Emma Multi", MembershipRole.MEMBER);

        engDept = departmentRepository.save(Department.builder()
                .organization(org)
                .name("Engineering")
                .departmentCode("ENG")
                .description("Platform & Product Engineering")
                .departmentHead(engHeadUser)
                .status("ACTIVE")
                .build());

        Employee ownerEmp = createEmp(ownerUser, "E-01", "Founder", null);
        createEmp(adminUser, "E-02", "Ops Admin", null);
        Employee engHeadEmp = createEmp(engHeadUser, "E-03", "Head of Engineering", engDept);
        Employee backendLeadEmp = createEmp(backendLeadUser, "E-04", "Backend Lead", engDept);
        backendEmp = createEmp(backendEmpUser, "E-05", "Backend Engineer", engDept);
        Employee frontendLeadEmp = createEmp(frontendLeadUser, "E-06", "Frontend Lead", engDept);
        Employee frontendEmp = createEmp(frontendEmpUser, "E-07", "Frontend Engineer", engDept);
        Employee multiTeamEmp = createEmp(multiTeamEmpUser, "E-08", "Fullstack QA", engDept);

        engDept.setHeadEmployee(engHeadEmp);
        engDept = departmentRepository.save(engDept);

        deptHeadAssignmentRepository.save(com.brick.department.entity.DepartmentHeadAssignment.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .department(engDept)
                .employee(engHeadEmp)
                .roleType("DEPARTMENT_HEAD")
                .active(true)
                .build());

        for (Employee e : new Employee[]{engHeadEmp, backendLeadEmp, backendEmp, frontendLeadEmp, frontendEmp, multiTeamEmp}) {
            departmentMemberRepository.save(DepartmentMember.builder()
                    .organization(org)
                    .department(engDept)
                    .employee(e)
                    .departmentRole("Member")
                    .membershipStatus("ACTIVE")
                    .primary(true)
                    .build());
        }

        teamBackendA = createTeam("Backend", "BE", engDept, backendLeadEmp, new Employee[]{backendLeadEmp, backendEmp, multiTeamEmp});
        teamFrontendB = createTeam("Frontend", "FE", engDept, frontendLeadEmp, new Employee[]{frontendLeadEmp, frontendEmp});
        teamQaC = createTeam("QA Platform", "QA", engDept, backendLeadEmp, new Employee[]{backendLeadEmp, multiTeamEmp});

        archivedTeam = teamRepository.save(Team.builder()
                .organization(org)
                .department(engDept)
                .code("ARC")
                .name("Archived Legacy Team")
                .description("Archived legacy team")
                .teamLead(ownerEmp)
                .status("ARCHIVED")
                .build());

        projectBackendA = createProject("API Platform", "Backend core API", engDept, teamBackendA, backendLeadUser);
        projectFrontendB = createProject("Design System", "Frontend UI system", engDept, teamFrontendB, frontendLeadUser);
        createProject("QA Automation", "E2E regression suite", engDept, teamQaC, backendLeadUser);

        backendTask1 = taskRepository.save(Task.builder()
                .organization(org)
                .project(projectBackendA)
                .taskCode("TASK-101")
                .title("API Integration Endpoint")
                .description("Integrate gateway")
                .creator(backendLeadUser)
                .assignee(backendEmpUser)
                .priority(TaskPriority.HIGH)
                .status(TaskStatus.IN_PROGRESS)
                .dueDate(LocalDate.now().plusDays(5))
                .build());

        taskRepository.save(Task.builder()
                .organization(org)
                .project(projectBackendA)
                .taskCode("TASK-102")
                .title("Secret DB Key Rotation")
                .description("Internal DB hardening")
                .creator(backendLeadUser)
                .assignee(backendLeadUser)
                .priority(TaskPriority.URGENT)
                .status(TaskStatus.TODO)
                .dueDate(LocalDate.now().plusDays(3))
                .build());

        backendDoc1 = projectDocumentRepository.save(ProjectDocument.builder()
                .organization(org)
                .project(projectBackendA)
                .docNumber("DOCUMENT / 001")
                .title("API Integration Spec")
                .content("Public contract for integration task")
                .author(backendLeadUser)
                .build());

        projectDocumentRepository.save(ProjectDocument.builder()
                .organization(org)
                .project(projectBackendA)
                .docNumber("DOCUMENT / 002")
                .title("Internal Security Runbook")
                .content("Confidential backend ops notes")
                .author(backendLeadUser)
                .build());

        dailyUpdateRepository.save(DailyUpdate.builder()
                .organization(org)
                .project(projectBackendA)
                .user(backendEmpUser)
                .updateDate(LocalDate.now())
                .completedSummary("Shipped OAuth token validation")
                .status(DailyUpdateStatus.SUBMITTED)
                .submittedAt(Instant.now())
                .build());

        ownerSession = login(ownerUser.getEmail());
        adminSession = login(adminUser.getEmail());
        engHeadSession = login(engHeadUser.getEmail());
        backendLeadSession = login(backendLeadUser.getEmail());
        backendEmpSession = login(backendEmpUser.getEmail());
        frontendLeadSession = login(frontendLeadUser.getEmail());
        frontendEmpSession = login(frontendEmpUser.getEmail());
        multiTeamSession = login(multiTeamEmpUser.getEmail());
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("Strict same-department Team A vs Team B isolation across projects, tasks, docs, updates, activity, search, and pinning")
    void enforcesSameDepartmentTeamIsolationAcrossAllModules() throws Exception {
        // 1. Backend Employee opens Backend project -> Allowed; opens Frontend project -> Denied
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(backendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectName", is("API Platform")))
                .andExpect(jsonPath("$.visibilityScope", is("TEAM_RESTRICTED")));

        mockMvc.perform(get("/api/projects/" + projectFrontendB.getId()).session(backendEmpSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectFrontendB.getId() + "/overview").session(backendEmpSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectFrontendB.getId() + "/tasks").session(backendEmpSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectFrontendB.getId() + "/documents").session(backendEmpSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectFrontendB.getId() + "/activities").session(backendEmpSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectFrontendB.getId() + "/daily-updates").session(backendEmpSession))
                .andExpect(status().isForbidden());

        // 2. Backend Team Lead cannot access Frontend project, and Frontend Team Lead cannot access Backend project
        mockMvc.perform(get("/api/projects/" + projectFrontendB.getId()).session(backendLeadSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(frontendLeadSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId() + "/reports").session(frontendLeadSession))
                .andExpect(status().isForbidden());

        // 3. Frontend employee cannot upload document into Backend project or pin Backend project
        mockMvc.perform(post("/api/projects/documents")
                        .session(frontendEmpSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"" + projectBackendA.getId() + "\",\"title\":\"Sneaky Doc\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/projects/" + projectBackendA.getId() + "/pin")
                        .session(frontendEmpSession)
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/projects/ongoing-available").session(frontendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("Design System")))
                .andExpect(jsonPath("$[*].name", not(hasItem("API Platform"))));

        // 4. Projects list & Search strictly filter out sibling team projects
        mockMvc.perform(get("/api/projects").session(backendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("API Platform")))
                .andExpect(jsonPath("$[*].name", not(hasItem("Design System"))));

        mockMvc.perform(get("/api/search?q=Design").session(backendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(0)));

        // 5. Department Head sees BOTH Team A and Team B projects; Owner sees ALL
        mockMvc.perform(get("/api/departments/" + engDept.getId() + "/projects").session(engHeadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItems("API Platform", "Design System", "QA Automation")));

        mockMvc.perform(get("/api/projects").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItems("API Platform", "Design System", "QA Automation")));

        // 6. Multi-team employee (Backend + QA) sees API Platform and QA Automation, NOT Design System
        mockMvc.perform(get("/api/projects").session(multiTeamSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItems("API Platform", "QA Automation")))
                .andExpect(jsonPath("$[*].name", not(hasItem("Design System"))));
    }

    @Test
    @DisplayName("Limited task-only collaboration grant exposes ONLY granted task & doc, hiding unrelated project data")
    void limitedTaskCollaborationIsolatesOtherTasksDocsUpdatesAndActivity() throws Exception {
        // Grant Frontend Team B LIMITED_COLLABORATION for ONLY backendTask1 and backendDoc1
        MvcResult grantRes = mockMvc.perform(post("/api/projects/" + projectBackendA.getId() + "/access-grants")
                        .session(backendLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "granteeType": "TEAM",
                                  "granteeId": "%s",
                                  "accessScope": "LIMITED_COLLABORATION",
                                  "permissionLevel": "CONTRIBUTOR",
                                  "taskIds": ["%s"],
                                  "documentIds": ["%s"],
                                  "canEditTasks": true,
                                  "reason": "Cross-team API integration task"
                                }
                                """.formatted(teamFrontendB.getId(), backendTask1.getId(), backendDoc1.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessScope", is("LIMITED_COLLABORATION")))
                .andReturn();
        String grantId = JsonPath.read(grantRes.getResponse().getContentAsString(), "$.id");

        // Frontend employee gets LIMITED_TASK_ONLY project context
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(frontendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.callerAccessMode", is("LIMITED_TASK_ONLY")))
                .andExpect(jsonPath("$.taskAccessGrants", hasSize(1)));

        // Sees ONLY TASK-101, NOT TASK-102
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId() + "/tasks").session(frontendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskGroups[*].tasks[*].title", hasItem("API Integration Endpoint")))
                .andExpect(jsonPath("$.taskGroups[*].tasks[*].title", not(hasItem("Secret DB Key Rotation"))));

        // Sees ONLY API Integration Spec, NOT Internal Security Runbook
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId() + "/documents").session(frontendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.library.documents[*].title", hasItem("API Integration Spec")))
                .andExpect(jsonPath("$.library.documents[*].title", not(hasItem("Internal Security Runbook"))));

        // Still BLOCKED from private daily updates, project activity, reports, and access management
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId() + "/activities").session(frontendEmpSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId() + "/daily-updates").session(frontendEmpSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId() + "/reports").session(frontendEmpSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId() + "/access").session(frontendEmpSession))
                .andExpect(status().isForbidden());

        // Revoke grant -> Team B immediately loses limited access
        mockMvc.perform(delete("/api/projects/" + projectBackendA.getId() + "/access-grants/" + grantId)
                        .session(backendLeadSession)
                        .with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(frontendEmpSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId() + "/tasks").session(frontendEmpSession))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Ending Team A membership immediately revokes Team A project access while preserving history")
    void endingTeamMembershipRevokesProjectAccessWhilePreservingHistory() throws Exception {
        // Explicit project_members record added while member was in Team A
        projectMemberRepository.save(ProjectMember.builder()
                .organization(org)
                .project(projectBackendA)
                .user(backendEmpUser)
                .role("CONTRIBUTOR")
                .sourceType("TEAM_SYNCED")
                .build());

        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(backendEmpSession))
                .andExpect(status().isOk());

        // Remove Bob from Backend Team A
        mockMvc.perform(delete("/api/teams/" + teamBackendA.getId() + "/members/" + backendEmp.getId())
                        .session(engHeadSession)
                        .with(csrf()))
                .andExpect(status().isOk());

        // Bob immediately loses access to Team A project
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(backendEmpSession))
                .andExpect(status().isForbidden());

        // Historical daily update record remains preserved in DB
        assertThat(dailyUpdateRepository.findByOrganizationIdAndProjectIdOrderByUpdateDateDesc(org.getId(), projectBackendA.getId()))
                .isNotEmpty();
    }

    @Test
    @DisplayName("Project transfer moves ownership to Team B, revokes Team A access, and records audit history")
    void projectTransferMovesAccessFromTeamAToTeamB() throws Exception {
        // Preview transfer from Backend A -> Frontend B
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId() + "/team-transfer-preview")
                        .param("targetTeamId", teamFrontendB.getId().toString())
                        .session(engHeadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentTeamName", is("Backend")))
                .andExpect(jsonPath("$.targetTeamName", is("Frontend")));

        // Execute transfer
        mockMvc.perform(put("/api/projects/" + projectBackendA.getId() + "/team")
                        .session(engHeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetDepartmentId": "%s",
                                  "targetTeamId": "%s",
                                  "newTeamLeadId": "%s",
                                  "preserveExistingAccessGrants": false,
                                  "reason": "Realigning ownership to Frontend"
                                }
                                """.formatted(engDept.getId(), teamFrontendB.getId(), frontendLeadUser.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.primaryTeamName", is("Frontend")))
                .andExpect(jsonPath("$.projectLeadName", is("Sarah Miller")));

        // Former Team A lead & employee no longer have access
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(backendLeadSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(backendEmpSession))
                .andExpect(status().isForbidden());

        // New Team B lead & employee now have full access
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(frontendLeadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.callerAccessMode", is("FULL")));
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(frontendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.callerAccessMode", is("FULL")));
    }

    @Test
    @DisplayName("Admin access respects explicit permissions and Project creation enforces team allocation & scope")
    void adminPermissionControlAndCreateValidation() throws Exception {
        // Admin initially has access; revoking Projects:VIEW blocks Admin cleanly
        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(adminSession))
                .andExpect(status().isOk());

        MvcResult ovRes = mockMvc.perform(post("/api/settings/overrides")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "moduleName": "Projects",
                                  "actionName": "VIEW",
                                  "effect": "REVOKE",
                                  "reason": "Restrict project portfolio view"
                                }
                                """.formatted(adminUser.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        String ovId = JsonPath.read(ovRes.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(adminSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/settings/overrides/" + ovId).session(ownerSession).with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/projects/" + projectBackendA.getId()).session(adminSession))
                .andExpect(status().isOk());

        // Creating a project into an archived team is rejected (400)
        mockMvc.perform(post("/api/projects")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Archived Team Proj",
                                  "description": "Should fail",
                                  "departmentId": "%s",
                                  "teamId": "%s"
                                }
                                """.formatted(engDept.getId(), archivedTeam.getId())))
                .andExpect(status().isBadRequest());

        // Backend Team Lead (granted Projects:CREATE) cannot create project inside sibling Frontend team
        MvcResult createOv = mockMvc.perform(post("/api/settings/overrides")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "moduleName": "Projects",
                                  "actionName": "CREATE",
                                  "effect": "GRANT",
                                  "reason": "Team Lead project creation"
                                }
                                """.formatted(backendLeadUser.getId())))
                .andExpect(status().isCreated())
                .andReturn();

        mockMvc.perform(post("/api/projects")
                        .session(backendLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Cross Team Hijack",
                                  "description": "Unauthorized allocation",
                                  "departmentId": "%s",
                                  "teamId": "%s"
                                }
                                """.formatted(engDept.getId(), teamFrontendB.getId())))
                .andExpect(status().isForbidden());

        // Creating in own Backend team succeeds with 201 Created
        mockMvc.perform(post("/api/projects")
                        .session(backendLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Backend Telemetry",
                                  "description": "Valid team-scoped project",
                                  "departmentId": "%s",
                                  "teamId": "%s"
                                }
                                """.formatted(engDept.getId(), teamBackendA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.team", is("Backend")))
                .andExpect(jsonPath("$.visibilityScope", is("TEAM_RESTRICTED")));
        assertThat(createOv.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void testTeamLeadAddMemberAndDepartmentHeadEditLead() throws Exception {
        Project orgOwnedProject = projectRepository.save(Project.builder()
                .organization(org)
                .name("Backend Lead Access Test")
                .description("Owned by org owner, led by backend lead")
                .departmentId(engDept.getId())
                .teamId(teamBackendA.getId())
                .teamName(teamBackendA.getName())
                .teamLead(backendLeadUser)
                .owner(ownerUser)
                .createdBy(ownerUser)
                .visibilityScope("TEAM_RESTRICTED")
                .accessPolicy("ASSIGNED_TEAM_AND_MANAGEMENT")
                .status(ProjectStatus.ACTIVE)
                .startDate(LocalDate.now().minusDays(1))
                .dueDate(LocalDate.now().plusDays(14))
                .build());
        projectTeamAssignmentRepository.save(ProjectTeamAssignment.builder()
                .organization(org)
                .project(orgOwnedProject)
                .team(teamBackendA)
                .primary(true)
                .assignedBy(ownerUser)
                .build());

        // 1. Team Lead sees canManageMembers=true, canChangeLead=false, leadershipContacts, can add an employee, cannot change project Team Lead
        mockMvc.perform(get("/api/projects/{id}/access", orgOwnedProject.getId())
                        .session(backendLeadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canManageMembers", is(true)))
                .andExpect(jsonPath("$.canChangeLead", is(false)))
                .andExpect(jsonPath("$.departmentCode", is("ENG")))
                .andExpect(jsonPath("$.leadershipContacts[?(@.roleLabel=='Department Head')].fullName", hasItem(engHeadUser.getFullName())))
                .andExpect(jsonPath("$.leadershipContacts[?(@.roleLabel=='Team Lead')].fullName", hasItem(backendLeadUser.getFullName())));

        mockMvc.perform(post("/api/projects/{id}/members", orgOwnedProject.getId())
                        .session(backendLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "role": "CONTRIBUTOR"
                                }
                                """.formatted(frontendEmpUser.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId", is(frontendEmpUser.getId().toString())));

        mockMvc.perform(patch("/api/projects/{id}/lead", orgOwnedProject.getId())
                        .session(backendLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "teamLeadId": "%s"
                                }
                                """.formatted(backendEmpUser.getId())))
                .andExpect(status().isForbidden());

        // 2. Ordinary Employee is denied for both adding members and changing project Team Lead
        mockMvc.perform(post("/api/projects/{id}/members", orgOwnedProject.getId())
                        .session(backendEmpSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "role": "CONTRIBUTOR"
                                }
                                """.formatted(frontendLeadUser.getId())))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/projects/{id}/lead", orgOwnedProject.getId())
                        .session(backendEmpSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "teamLeadId": "%s"
                                }
                                """.formatted(backendEmpUser.getId())))
                .andExpect(status().isForbidden());

        // 3. Department Head sees canChangeLead=true and can update the project Team Lead
        mockMvc.perform(get("/api/projects/{id}/access", orgOwnedProject.getId())
                        .session(engHeadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canManageMembers", is(true)))
                .andExpect(jsonPath("$.canChangeLead", is(true)));

        mockMvc.perform(patch("/api/projects/{id}/lead", orgOwnedProject.getId())
                        .session(engHeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "teamLeadId": "%s"
                                }
                                """.formatted(backendEmpUser.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectLeadId", is(backendEmpUser.getId().toString())))
                .andExpect(jsonPath("$.projectLeadName", is(backendEmpUser.getFullName())));
    }

    @Test
    void testProjectNeedsDocumentResourcesAndCommentsWorkflow() throws Exception {
        // 0. Ordinary employee sees canCreateDocument=false and cannot add documents (403 Forbidden)
        mockMvc.perform(get("/api/projects/{id}/documents", projectBackendA.getId())
                        .session(backendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canCreateDocument", is(false)));

        mockMvc.perform(post("/api/projects/documents")
                        .session(backendEmpSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "projectId": "%s",
                                  "title": "Unauthorized Need",
                                  "category": "Needs",
                                  "content": "Should be denied"
                                }
                                """.formatted(projectBackendA.getId())))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/projects/{id}/documents", projectBackendA.getId())
                        .session(backendLeadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canCreateDocument", is(true)));

        // 1. Create a Needs document with initial image and URL
        MvcResult createRes = mockMvc.perform(post("/api/projects/documents")
                        .session(backendLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "projectId": "%s",
                                  "title": "API Payment Gateway Need",
                                  "category": "Needs",
                                  "content": "Support webhook retries and idempotency keys.",
                                  "resources": [
                                    {
                                      "resourceType": "IMAGE",
                                      "label": "Flow Diagram",
                                      "url": "https://example.com/flow.png"
                                    },
                                    {
                                      "resourceType": "URL",
                                      "label": "Payment Spec",
                                      "url": "https://example.com/spec"
                                    }
                                  ]
                                }
                                """.formatted(projectBackendA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title", is("API Payment Gateway Need")))
                .andReturn();

        String docId = com.jayway.jsonpath.JsonPath.read(createRes.getResponse().getContentAsString(), "$.id");

        // 2. Reject invalid javascript: URL
        mockMvc.perform(post("/api/projects/{id}/documents/{docId}/resources", projectBackendA.getId(), docId)
                        .session(backendLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resourceType": "URL",
                                  "label": "Bad Link",
                                  "url": "javascript:alert(1)"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // 3. Team member posts a comment, then fetches full document detail
        MvcResult commentRes = mockMvc.perform(post("/api/projects/{id}/documents/{docId}/comments", projectBackendA.getId(), docId)
                        .session(backendEmpSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "body": "Should we include exponential backoff?"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.body", is("Should we include exponential backoff?")))
                .andReturn();
        String commentId = com.jayway.jsonpath.JsonPath.read(commentRes.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/projects/{id}/documents/{docId}", projectBackendA.getId(), docId)
                        .session(backendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canEditDocument", is(false)))
                .andExpect(jsonPath("$.resources", hasSize(2)))
                .andExpect(jsonPath("$.comments", hasSize(1)))
                .andExpect(jsonPath("$.comments[0].body", is("Should we include exponential backoff?")));

        // 3b. Ordinary Employee cannot edit the document (403 Forbidden)
        mockMvc.perform(put("/api/projects/{id}/documents/{docId}", projectBackendA.getId(), docId)
                        .session(backendEmpSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Hijacked Title",
                                  "content": "Unauthorized edit"
                                }
                                """))
                .andExpect(status().isForbidden());

        // 3c. Team Lead sees canEditDocument=true, edits document inline, and history records who edited what and when
        mockMvc.perform(get("/api/projects/{id}/documents/{docId}", projectBackendA.getId(), docId)
                        .session(backendLeadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canEditDocument", is(true)));

        mockMvc.perform(put("/api/projects/{id}/documents/{docId}", projectBackendA.getId(), docId)
                        .session(backendLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "API Payment Gateway Need v2",
                                  "category": "Needs",
                                  "content": "Support webhook retries, idempotency keys, and dead-letter alerts."
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title", is("API Payment Gateway Need v2")));

        mockMvc.perform(get("/api/projects/{id}/documents/{docId}/history", projectBackendA.getId(), docId)
                        .session(backendEmpSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].action", is("EDITED")))
                .andExpect(jsonPath("$[0].editorName", is(backendLeadUser.getFullName())))
                .andExpect(jsonPath("$[0].changedFields", containsString("title")))
                .andExpect(jsonPath("$[0].previousTitle", is("API Payment Gateway Need")))
                .andExpect(jsonPath("$[0].newTitle", is("API Payment Gateway Need v2")));

        // 4. Cross-team member is denied access to the document
        mockMvc.perform(get("/api/projects/{id}/documents/{docId}", projectBackendA.getId(), docId)
                        .session(frontendEmpSession))
                .andExpect(status().isForbidden());

        // 5. Author deletes their own comment
        mockMvc.perform(delete("/api/projects/{id}/documents/{docId}/comments/{commentId}",
                        projectBackendA.getId(), docId, commentId)
                        .session(backendEmpSession)
                        .with(csrf()))
                .andExpect(status().isNoContent());
    }

    private User createUser(String email, String fullName, MembershipRole role) {
        User u = userRepository.save(User.builder()
                .email(email)
                .fullName(fullName)
                .passwordHash(passwordEncoder.encode("Password123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(u)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        return u;
    }

    private Employee createEmp(User user, String code, String title, Department dept) {
        return employeeRepository.save(Employee.builder()
                .organization(org)
                .user(user)
                .employeeIdNumber(code)
                .initials(computeInitials(user.getFullName()))
                .fullName(user.getFullName())
                .email(user.getEmail())
                .jobTitle(title)
                .department(dept)
                .departmentName(dept != null ? dept.getName() : null)
                .status("ACTIVE")
                .build());
    }

    private String computeInitials(String name) {
        String[] parts = name.trim().split("\\s+");
        if (parts.length > 1) return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
        return name.substring(0, Math.min(2, name.length())).toUpperCase();
    }

    private Team createTeam(String name, String code, Department dept, Employee lead, Employee[] members) {
        Team team = teamRepository.save(Team.builder()
                .organization(org)
                .department(dept)
                .code(code)
                .name(name)
                .description(name + " engineering team")
                .teamLead(lead)
                .status("ACTIVE")
                .build());
        teamLeadAssignmentRepository.save(TeamLeadAssignment.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .team(team)
                .leadEmployee(lead)
                .roleType("TEAM_LEAD")
                .active(true)
                .build());
        for (Employee emp : members) {
            teamMemberRepository.save(TeamMember.builder()
                    .organization(org)
                    .team(team)
                    .employee(emp)
                    .memberRole(emp.getId().equals(lead.getId()) ? "Team Lead" : "Member")
                    .status("ACTIVE")
                    .build());
        }
        return team;
    }

    private Project createProject(String name, String desc, Department dept, Team team, User lead) {
        Project p = projectRepository.save(Project.builder()
                .organization(org)
                .name(name)
                .description(desc)
                .departmentId(dept.getId())
                .teamId(team.getId())
                .teamName(team.getName())
                .teamLead(lead)
                .owner(lead)
                .createdBy(ownerUser)
                .visibilityScope("TEAM_RESTRICTED")
                .accessPolicy("ASSIGNED_TEAM_AND_MANAGEMENT")
                .status(ProjectStatus.ACTIVE)
                .startDate(LocalDate.now().minusDays(2))
                .dueDate(LocalDate.now().plusDays(14))
                .build());
        projectTeamAssignmentRepository.save(ProjectTeamAssignment.builder()
                .organization(org)
                .project(p)
                .team(team)
                .primary(true)
                .assignedBy(ownerUser)
                .build());
        return p;
    }

    private MockHttpSession login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Department Head sees department projects on Today Dashboard even without direct team membership")
    void departmentHeadSeesDepartmentProjectsOnTodayDashboard() throws Exception {
        mockMvc.perform(get("/api/dashboard/data").session(engHeadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedProjects[*].id", hasItem(projectBackendA.getId().toString())))
                .andExpect(jsonPath("$.assignedProjects[0].roleLabel", is("Department Head")))
                .andExpect(jsonPath("$.heroPriority.projectId", notNullValue()));
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM daily_update_reminders");
        jdbcTemplate.execute("DELETE FROM daily_update_policies");
        jdbcTemplate.execute("DELETE FROM daily_update_blockers");
        jdbcTemplate.execute("DELETE FROM daily_update_tasks");
        jdbcTemplate.execute("DELETE FROM daily_update_comments");
        jdbcTemplate.execute("DELETE FROM daily_update_reviews");
        jdbcTemplate.execute("DELETE FROM daily_update_versions");
        jdbcTemplate.execute("DELETE FROM daily_updates");
        jdbcTemplate.execute("DELETE FROM project_document_access");
        jdbcTemplate.execute("DELETE FROM project_task_access");
        jdbcTemplate.execute("DELETE FROM project_access_grants");
        jdbcTemplate.execute("DELETE FROM user_permission_overrides");
        jdbcTemplate.execute("DELETE FROM manager_scope_assignments");
        jdbcTemplate.execute("DELETE FROM user_pinned_projects");
        jdbcTemplate.execute("DELETE FROM project_document_history");
        jdbcTemplate.execute("DELETE FROM project_document_comments");
        jdbcTemplate.execute("DELETE FROM project_document_resources");
        jdbcTemplate.execute("DELETE FROM project_documents");
        jdbcTemplate.execute("DELETE FROM project_decisions");
        jdbcTemplate.execute("DELETE FROM project_specifications");
        jdbcTemplate.execute("DELETE FROM project_members");
        jdbcTemplate.execute("DELETE FROM project_activity_comments");
        jdbcTemplate.execute("DELETE FROM project_activity_reads");
        jdbcTemplate.execute("DELETE FROM project_activity_mentions");
        jdbcTemplate.execute("DELETE FROM user_project_activity_cursors");
        jdbcTemplate.execute("DELETE FROM activity_events");
        jdbcTemplate.execute("DELETE FROM tasks");
        jdbcTemplate.execute("DELETE FROM project_milestones");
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
        jdbcTemplate.execute("UPDATE employees SET department_id = NULL");
        jdbcTemplate.execute("DELETE FROM teams");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM departments");
        jdbcTemplate.execute("DELETE FROM notifications");
        jdbcTemplate.execute("DELETE FROM employee_invitation_deliveries");
        jdbcTemplate.execute("DELETE FROM employee_invitation_events");
        jdbcTemplate.execute("DELETE FROM invitations");
        jdbcTemplate.execute("DELETE FROM legal_acceptances");
        jdbcTemplate.execute("DELETE FROM user_profiles");
        jdbcTemplate.execute("DELETE FROM email_verifications");
        jdbcTemplate.execute("DELETE FROM organization_memberships");
        jdbcTemplate.execute("DELETE FROM users");
        jdbcTemplate.execute("DELETE FROM organizations");
    }
}
