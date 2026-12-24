package com.brick.dailyupdate;

import com.brick.attendance.entity.AttendanceRecord;
import com.brick.attendance.entity.AttendanceStatus;
import com.brick.attendance.repository.AttendanceRecordRepository;
import com.brick.dailyupdate.entity.DailyUpdateBlocker;
import com.brick.dailyupdate.repository.DailyUpdateBlockerRepository;
import com.brick.dailyupdate.repository.DailyUpdateVersionRepository;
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
import com.brick.project.entity.ProjectMember;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.task.entity.KanbanColumn;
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
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class DailyUpdateWorkflowIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private TeamMemberRepository teamMemberRepository;
    @Autowired private TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private AttendanceRecordRepository attendanceRepository;
    @Autowired private DailyUpdateVersionRepository versionRepository;
    @Autowired private DailyUpdateBlockerRepository blockerRepository;
    @Autowired private com.brick.dailyupdate.service.DailyUpdateWorkflowService workflowService;

    private MockMvc mockMvc;

    private Organization org;
    private Department engDept;
    private Team backendTeam;
    private Team qaTeam;
    private User ownerUser;
    private User leadUser;
    private User empUser;
    private User otherTeamLeadUser;
    private Project backendProject;
    private Task empHighTask;
    private Task otherLeadUrgentTask;

    private MockHttpSession ownerSession;
    private MockHttpSession leadSession;
    private MockHttpSession empSession;
    private MockHttpSession otherLeadSession;

    @BeforeEach
    void setUp() throws Exception {
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        workflowService.setClock(java.time.Clock.fixed(
                java.time.LocalDate.now(zone).atTime(10, 0).atZone(zone).toInstant(), zone));
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        cleanDatabase();

        String tag = UUID.randomUUID().toString().substring(0, 8);

        org = organizationRepository.save(Organization.builder()
                .name("Brick Workflow HQ " + tag)
                .status(OrganizationStatus.ACTIVE)
                .build());

        engDept = departmentRepository.save(Department.builder()
                .organization(org)
                .name("Engineering")
                .description("Software engineering and platform architecture")
                .departmentCode("ENG-" + tag.toUpperCase())
                .status("ACTIVE")
                .build());

        ownerUser = createMember("owner_" + tag + "@brick.app", "Olivia Owner", "Founder", MembershipRole.OWNER, "OO");
        leadUser = createMember("lead_" + tag + "@brick.app", "Alex Rivera", "Team Lead", MembershipRole.MEMBER, "AR");
        empUser = createMember("dev_" + tag + "@brick.app", "Peter Kim", "Backend Engineer", MembershipRole.MEMBER, "PK");
        otherTeamLeadUser = createMember("qalead_" + tag + "@brick.app", "David QA", "QA Lead", MembershipRole.MEMBER, "DQ");

        Employee leadEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), leadUser.getId()).orElseThrow();
        Employee devEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), empUser.getId()).orElseThrow();
        Employee qaEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), otherTeamLeadUser.getId()).orElseThrow();

        backendTeam = teamRepository.save(Team.builder()
                .organization(org)
                .department(engDept)
                .name("Backend Team")
                .description("Core backend APIs and RBAC services")
                .code("BE-" + tag)
                .teamLead(leadEmp)
                .status("ACTIVE")
                .build());
        teamLeadAssignmentRepository.save(TeamLeadAssignment.builder()
                .organization(org)
                .team(backendTeam)
                .leadEmployee(leadEmp)
                .roleType("PRIMARY_LEAD")
                .active(true)
                .build());
        teamMemberRepository.save(TeamMember.builder().organization(org).team(backendTeam).employee(leadEmp).memberRole("Team Lead").status("ACTIVE").build());
        teamMemberRepository.save(TeamMember.builder().organization(org).team(backendTeam).employee(devEmp).memberRole("Member").status("ACTIVE").build());

        qaTeam = teamRepository.save(Team.builder()
                .organization(org)
                .department(engDept)
                .name("QA Team")
                .description("Quality engineering and release verification")
                .code("QA-" + tag)
                .teamLead(qaEmp)
                .status("ACTIVE")
                .build());
        teamLeadAssignmentRepository.save(TeamLeadAssignment.builder()
                .organization(org)
                .team(qaTeam)
                .leadEmployee(qaEmp)
                .roleType("PRIMARY_LEAD")
                .active(true)
                .build());
        teamMemberRepository.save(TeamMember.builder().organization(org).team(qaTeam).employee(qaEmp).memberRole("Team Lead").status("ACTIVE").build());

        backendProject = projectRepository.save(Project.builder()
                .organization(org)
                .name("Core API & RBAC Hardening")
                .projectCode("PRJ-002")
                .departmentId(engDept.getId())
                .teamId(backendTeam.getId())
                .teamName(backendTeam.getName())
                .owner(ownerUser)
                .teamLead(leadUser)
                .status(ProjectStatus.ACTIVE)
                .dueDate(LocalDate.now().plusDays(10))
                .build());

        projectMemberRepository.save(ProjectMember.builder().organization(org).project(backendProject).user(leadUser).role("LEAD").build());
        projectMemberRepository.save(ProjectMember.builder().organization(org).project(backendProject).user(empUser).role("MEMBER").build());

        empHighTask = taskRepository.save(Task.builder()
                .organization(org)
                .project(backendProject)
                .creator(leadUser)
                .assignee(empUser)
                .taskCode("TASK-104")
                .title("API authentication validation")
                .priority(TaskPriority.HIGH)
                .status(TaskStatus.IN_PROGRESS)
                .kanbanColumn(KanbanColumn.NOW)
                .dueDate(LocalDate.now())
                .build());

        otherLeadUrgentTask = taskRepository.save(Task.builder()
                .organization(org)
                .project(backendProject)
                .creator(ownerUser)
                .assignee(leadUser)
                .taskCode("TASK-109")
                .title("Key rotation rollout")
                .priority(TaskPriority.URGENT)
                .status(TaskStatus.TODO)
                .kanbanColumn(KanbanColumn.NEXT)
                .dueDate(LocalDate.now().plusDays(2))
                .build());

        ownerSession = login(ownerUser.getEmail());
        leadSession = login(leadUser.getEmail());
        empSession = login(empUser.getEmail());
        otherLeadSession = login(otherTeamLeadUser.getEmail());
    }

    private User createMember(String email, String name, String jobTitle, MembershipRole role, String initials) {
        User u = userRepository.save(User.builder()
                .email(email)
                .fullName(name)
                .passwordHash(passwordEncoder.encode("Secret123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(u)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        employeeRepository.save(Employee.builder()
                .organization(org)
                .user(u)
                .fullName(name)
                .email(email)
                .initials(initials)
                .jobTitle(jobTitle)
                .department(engDept)
                .departmentName(engDept.getName())
                .status("ACTIVE")
                .build());
        return u;
    }

    private MockHttpSession login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Secret123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Fixed clock verifies before-cutoff submits as SUBMITTED and after-cutoff submits as LATE")
    void testSubmitBeforeAndAfterCutoffWithFixedClock() throws Exception {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);

        // 1. Before 17:31 cutoff (10:00) -> SUBMITTED
        workflowService.setClock(java.time.Clock.fixed(today.atTime(10, 0).atZone(zone).toInstant(), zone));
        MvcResult earlyDraft = mockMvc.perform(post("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(empSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completedSummary\":\"Morning work\",\"progressSummary\":\"On track\",\"hasBlockers\":false,\"status\":\"DRAFT\",\"autosave\":true}"))
                .andExpect(status().isCreated())
                .andReturn();
        String earlyId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(earlyDraft.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(post("/api/daily-updates/" + earlyId + "/submit")
                        .session(empSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hasBlockers\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        // 2. After 17:31 cutoff (19:00) -> LATE (using leadUser for a separate update row)
        workflowService.setClock(java.time.Clock.fixed(today.atTime(19, 0).atZone(zone).toInstant(), zone));
        MvcResult lateDraft = mockMvc.perform(post("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(leadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completedSummary\":\"Evening work\",\"progressSummary\":\"Wrapping up\",\"hasBlockers\":false,\"status\":\"DRAFT\",\"autosave\":true}"))
                .andExpect(status().isCreated())
                .andReturn();
        String lateId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(lateDraft.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(post("/api/daily-updates/" + lateId + "/submit")
                        .session(leadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hasBlockers\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LATE"));
    }

    @Test
    @DisplayName("Full employee submit workflow: draft autosave, task completion validation, immutable versioning, and weighted project progress")
    void testDraftSubmitTaskValidationAndVersioning() throws Exception {
        // Ensure on-time cutoff window regardless of wall-clock hour when tests run
        mockMvc.perform(put("/api/daily-updates/policies")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportingFrequency": "DAILY",
                                  "workingDays": "MON,TUE,WED,THU,FRI,SAT,SUN",
                                  "submissionDeadlineTime": "23:58",
                                  "reminderTime": "23:00",
                                  "lateThresholdTime": "23:59",
                                  "escalationTime": "10:00",
                                  "allowEditAfterSubmit": true,
                                  "requireTomorrowPlan": false,
                                  "requireCompletedOrProgress": true
                                }
                                """))
                .andExpect(status().isOk());

        // 1. Load Today context for employee (only tasks assigned to the logged-in employee)
        mockMvc.perform(get("/api/daily-updates/my/today")
                        .param("projectId", backendProject.getId().toString())
                        .session(empSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedProjectId").value(backendProject.getId().toString()))
                .andExpect(jsonPath("$.currentUpdate.status").value("NOT_STARTED"))
                .andExpect(jsonPath("$.projectTasks", hasSize(1)))
                .andExpect(jsonPath("$.projectTasks[0].id").value(empHighTask.getId().toString()));

        // 2. Employee CANNOT silently complete leadUser's unassigned task via Daily Update
        String illegalDraftPayload = """
                {
                  "completedSummary": "Attempt unauthorized task completion",
                  "hasBlockers": false,
                  "status": "DRAFT",
                  "autosave": true,
                  "completedTasks": [
                    { "taskId": "%s", "markCompleted": true }
                  ]
                }
                """.formatted(otherLeadUrgentTask.getId());

        mockMvc.perform(post("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(illegalDraftPayload))
                .andExpect(status().isForbidden());

        // 3. Employee saves draft with their own task & Other work completed (should not create extra tasks)
        int taskCountBefore = taskRepository.findByProjectIdWithDetails(backendProject.getId()).size();
        String draftPayload = """
                {
                  "completedSummary": "Validated JWT and CSRF checks",
                  "otherWorkCompleted": "Helped onboard staging test fixture",
                  "progressSummary": "Working on integration suite",
                  "tomorrowPlan": "Finish remaining RBAC endpoints",
                  "hasBlockers": false,
                  "status": "DRAFT",
                  "autosave": true,
                  "completedTasks": [
                    { "taskId": "%s", "markCompleted": true }
                  ]
                }
                """.formatted(empHighTask.getId());

        MvcResult draftRes = mockMvc.perform(post("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(draftPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();

        String updateId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(draftRes.getResponse().getContentAsString()).get("id").asText();

        // Draft must NOT prematurely mark task completed before submission
        Task beforeSubmitTask = taskRepository.findById(empHighTask.getId()).orElseThrow();
        assertThat(beforeSubmitTask.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);

        // Draft must NOT appear in project feed (not even for leads/authors) and leads cannot inspect another user's draft directly
        mockMvc.perform(get("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(leadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updates", hasSize(0)))
                .andExpect(jsonPath("$.submittedTodayCount").value(0));

        mockMvc.perform(get("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(empSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updates", hasSize(0)));

        mockMvc.perform(get("/api/daily-updates/" + updateId)
                        .session(leadSession))
                .andExpect(status().isForbidden());

        // 4. Submit Daily Update -> marks authorized task completed, creates immutable version 1, computes weighted progress (3 / (3+4) = 43%)
        mockMvc.perform(post("/api/daily-updates/" + updateId + "/submit")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hasBlockers\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.revisionNumber").value(1));

        Task afterSubmitTask = taskRepository.findById(empHighTask.getId()).orElseThrow();
        assertThat(afterSubmitTask.getStatus()).isEqualTo(TaskStatus.COMPLETED);
        assertThat(taskRepository.findByProjectIdWithDetails(backendProject.getId())).hasSize(taskCountBefore);
        assertThat(versionRepository.findByDailyUpdateIdOrderByVersionNumberDesc(UUID.fromString(updateId))).hasSize(1);

        // 5. Verify Project Daily Updates endpoint returns weighted task progress = 43% (HIGH=3 completed out of HIGH=3 + URGENT=4 = 7)
        mockMvc.perform(get("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(leadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliverySummary.weightedTaskProgress").value(43))
                .andExpect(jsonPath("$.submittedTodayCount").value(1))
                .andExpect(jsonPath("$.awaitingReviewCount").value(1));
    }

    @Test
    @DisplayName("Review, clarification, resubmission preserving late flag, RBAC isolation, and overwrite protection")
    void testClarificationLateFlagAndReviewRbac() throws Exception {
        // Set policy late cutoff to 09:00 (before the pinned 10:00 test clock) so submission deterministically triggers LATE
        LocalTime pastCutoff = LocalTime.of(9, 0);
        String policyPayload = """
                {
                  "reportingFrequency": "DAILY",
                  "workingDays": "MON,TUE,WED,THU,FRI,SAT,SUN",
                  "submissionDeadlineTime": "%s",
                  "reminderTime": "00:01",
                  "lateThresholdTime": "%s",
                  "escalationTime": "10:00",
                  "allowEditAfterSubmit": false,
                  "requireTomorrowPlan": false,
                  "requireCompletedOrProgress": true
                }
                """.formatted(pastCutoff.format(DateTimeFormatter.ofPattern("H:mm")),
                pastCutoff.format(DateTimeFormatter.ofPattern("H:mm")));

        // L1 Employee cannot modify policy
        mockMvc.perform(put("/api/daily-updates/policies")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(policyPayload))
                .andExpect(status().isForbidden());

        // Owner sets policy
        mockMvc.perform(put("/api/daily-updates/policies")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(policyPayload))
                .andExpect(status().isOk());

        // Employee submits after cutoff -> status LATE, late = true
        String submitPayload = """
                {
                  "completedSummary": "Completed initial endpoint refactoring",
                  "hasBlockers": false,
                  "status": "SUBMITTED"
                }
                """;
        MvcResult res = mockMvc.perform(post("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LATE"))
                .andExpect(jsonPath("$.late").value(true))
                .andReturn();

        String updateId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(res.getResponse().getContentAsString()).get("id").asText();

        // Unrelated Team Lead (QA Team) CANNOT view or review Backend Team member's update
        mockMvc.perform(get("/api/daily-updates/" + updateId)
                        .session(otherLeadSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/daily-updates/" + updateId + "/clarification")
                        .session(otherLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Unauthorized check\"}"))
                .andExpect(status().isForbidden());

        // Assigned Backend Team Lead requests clarification (mandatory comment check first)
        mockMvc.perform(post("/api/daily-updates/" + updateId + "/clarification")
                        .session(leadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"   \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/daily-updates/" + updateId + "/clarification")
                        .session(leadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Please specify which endpoints passed unit tests\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_CLARIFICATION"));

        // Employee resubmits -> status RESUBMITTED, revision 2 created, late=true preserved!
        mockMvc.perform(post("/api/daily-updates/" + updateId + "/resubmit")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completedSummary\":\"Updated: /api/auth and /api/tasks unit tests passed\",\"hasBlockers\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESUBMITTED"))
                .andExpect(jsonPath("$.late").value(true))
                .andExpect(jsonPath("$.revisionNumber").value(2));

        // Lead marks Reviewed
        mockMvc.perform(post("/api/daily-updates/" + updateId + "/review")
                        .session(leadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"MARK_REVIEWED\",\"comment\":\"Looks great\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEWED"))
                .andExpect(jsonPath("$.late").value(true));

        // Once reviewed, direct edit/overwrite is rejected
        mockMvc.perform(put("/api/daily-updates/" + updateId)
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completedSummary\":\"Trying to overwrite reviewed update\",\"hasBlockers\":false}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Critical blocker persistence, lifecycle transitions, approved leave exemption, and team/department summaries")
    void testCriticalBlockerLifecycleLeaveAndSummaries() throws Exception {
        // Mark leadUser on APPROVED LEAVE today so team expected count excludes leadUser
        attendanceRepository.save(AttendanceRecord.builder()
                .organization(org)
                .employee(leadUser)
                .attendanceDate(LocalDate.now())
                .status(AttendanceStatus.ON_LEAVE)
                .build());

        // Verify Team Lead sees onLeaveToday = true
        mockMvc.perform(get("/api/daily-updates/my/today")
                        .session(leadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onLeaveToday").value(true));

        // Employee submits with CRITICAL blocker
        String blockedPayload = """
                {
                  "completedSummary": "Prepared database migration script",
                  "progressSummary": "Waiting to run migration against staging",
                  "hasBlockers": true,
                  "blockerItems": [
                    {
                      "title": "Staging Postgres role lacks CREATE INDEX permission",
                      "description": "CI pipeline fails with permission denied on staging schema.",
                      "relatedTaskId": "%s",
                      "category": "ACCESS_PERMISSION",
                      "severity": "CRITICAL",
                      "assistanceNeeded": "Grant DDL access or run migration as DBA"
                    }
                  ],
                  "status": "SUBMITTED"
                }
                """.formatted(empHighTask.getId());

        mockMvc.perform(post("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(blockedPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hasBlockers").value(true))
                .andExpect(jsonPath("$.blockerItems[0].escalated").value(true))
                .andExpect(jsonPath("$.blockerItems[0].status").value("REPORTED"));

        List<DailyUpdateBlocker> blockers = blockerRepository.findByOrganizationIdAndProjectIdOrderByCreatedAtDesc(org.getId(), backendProject.getId());
        assertThat(blockers).hasSize(1);
        UUID blockerId = blockers.get(0).getId();

        // Advance blocker lifecycle RESOLVED -> CLOSED
        mockMvc.perform(patch("/api/daily-updates/blockers/" + blockerId)
                        .session(leadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\",\"resolutionNotes\":\"DBA applied migration permissions\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        mockMvc.perform(patch("/api/daily-updates/blockers/" + blockerId)
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        // Team & Department summaries work accurately (1 expected since lead is ON_LEAVE; 1 submitted; 0 pending)
        mockMvc.perform(get("/api/teams/" + backendTeam.getId() + "/daily-updates/summary")
                        .session(leadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submittedUpdates").value(1))
                .andExpect(jsonPath("$.unresolvedBlockersCount").value(0));

        mockMvc.perform(get("/api/departments/" + engDept.getId() + "/daily-updates/summary")
                        .session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submittedUpdates").value(1));

        // Personal history returns stats
        mockMvc.perform(get("/api/daily-updates/my/history")
                        .session(empSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.totalSubmitted").value(1))
                .andExpect(jsonPath("$.stats.blockersReported").value(1))
                .andExpect(jsonPath("$.stats.blockersResolved").value(1));
    }

    @AfterEach
    void tearDown() {
        workflowService.setClock(java.time.Clock.systemDefaultZone());
        cleanDatabase();
    }

    @Test
    @DisplayName("Team Lead Mark as Read, Review Question/Feedback, and Employee Reply thread")
    void testTeamLeadMarkAsReadReviewFeedbackAndEmployeeReply() throws Exception {
        String draftBody = """
                {
                  "completedSummary": "Implemented API endpoint",
                  "progressSummary": "Writing unit tests",
                  "tomorrowPlan": "Code review",
                  "hasBlockers": false,
                  "status": "DRAFT",
                  "autosave": true
                }
                """;

        MvcResult draftRes = mockMvc.perform(post("/api/projects/" + backendProject.getId() + "/daily-updates")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(draftBody))
                .andExpect(status().isCreated())
                .andReturn();

        String updateId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(draftRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/daily-updates/" + updateId + "/submit")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hasBlockers\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        // 1. Team Lead marks update as Read (ACKNOWLEDGE) -> acknowledgedAt populated, status stays SUBMITTED
        mockMvc.perform(post("/api/daily-updates/" + updateId + "/review")
                        .session(leadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"ACKNOWLEDGE\",\"comment\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.acknowledgedAt").isNotEmpty());

        // 2. Team Lead asks a QUESTION and sends FEEDBACK
        mockMvc.perform(post("/api/daily-updates/" + updateId + "/comments")
                        .session(leadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Did you cover edge cases in the tests?\",\"commentType\":\"QUESTION\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.commentType").value("QUESTION"));

        mockMvc.perform(post("/api/daily-updates/" + updateId + "/comments")
                        .session(leadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Great progress overall.\",\"commentType\":\"FEEDBACK\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.commentType").value("FEEDBACK"));

        // 3. Employee replies to Team Lead's question/feedback
        mockMvc.perform(post("/api/daily-updates/" + updateId + "/comments")
                        .session(empSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Yes, added null and 403 boundary tests!\",\"commentType\":\"REPLY\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.commentType").value("REPLY"));

        // 4. Verify full thread is returned in /history
        mockMvc.perform(get("/api/daily-updates/" + updateId + "/history")
                        .session(empSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments", hasSize(3)))
                .andExpect(jsonPath("$.comments[0].commentType").value("QUESTION"))
                .andExpect(jsonPath("$.comments[1].commentType").value("FEEDBACK"))
                .andExpect(jsonPath("$.comments[2].commentType").value("REPLY"));

        // 5. Unauthorized user from another team cannot review or comment
        mockMvc.perform(post("/api/daily-updates/" + updateId + "/comments")
                        .session(otherLeadSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Unauthorized comment\",\"commentType\":\"COMMENT\"}"))
                .andExpect(status().isForbidden());
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM daily_update_reminders");
        jdbcTemplate.execute("DELETE FROM daily_update_policies");
        jdbcTemplate.execute("DELETE FROM daily_updates");
        jdbcTemplate.execute("DELETE FROM employee_shared_documents");
        jdbcTemplate.execute("DELETE FROM employee_collaborations");
        jdbcTemplate.execute("DELETE FROM employee_responsibilities");
        jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
        jdbcTemplate.execute("DELETE FROM workspace_security_policies");
        jdbcTemplate.execute("DELETE FROM workspace_integrations");
        jdbcTemplate.execute("DELETE FROM workspace_settings");
        jdbcTemplate.execute("DELETE FROM workspace_roles");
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
        jdbcTemplate.execute("UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL");
        jdbcTemplate.execute("UPDATE employees SET department_id = NULL");
        jdbcTemplate.execute("DELETE FROM employee_transfers");
        jdbcTemplate.execute("DELETE FROM team_transfers");
        jdbcTemplate.execute("DELETE FROM teams");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM departments");
        jdbcTemplate.execute("DELETE FROM organization_memberships");
        jdbcTemplate.execute("DELETE FROM notifications");
        jdbcTemplate.execute("DELETE FROM legal_acceptances");
        jdbcTemplate.execute("DELETE FROM user_profiles");
        jdbcTemplate.execute("DELETE FROM users");
        jdbcTemplate.execute("DELETE FROM organizations");
    }
}
