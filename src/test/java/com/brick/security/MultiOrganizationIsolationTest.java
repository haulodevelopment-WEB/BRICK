package com.brick.security;

import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectRepository;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class MultiOrganizationIsolationTest {

        @Autowired
        private WebApplicationContext context;

        private MockMvc mockMvc;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private OrganizationRepository organizationRepository;

        @Autowired
        private OrganizationMembershipRepository membershipRepository;

        @Autowired
        private ProjectRepository projectRepository;

        @Autowired
        private TaskRepository taskRepository;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

        private Organization orgAlpha;
        private Organization orgBeta;

        private User userAlpha;
        private User userBeta;

        private Project projectAlpha;
        private Project projectBeta;

        private Task taskBeta;

        private MockHttpSession sessionAlpha;
        private MockHttpSession sessionBeta;

        private String alphaOrgName;
        private String alphaFullName;
        private String alphaEmail;
        private String alphaPassword;

        private String betaOrgName;
        private String betaFullName;
        private String betaEmail;
        private String betaPassword;

        private String projectAlphaName;
        private String taskAlphaTitle;
        private String projectBetaName;
        private String taskBetaTitle;

        @BeforeEach
        void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(SecurityMockMvcConfigurers.springSecurity())
                                .build();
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
                jdbcTemplate.execute("UPDATE employees SET department_id = NULL");
                jdbcTemplate.execute("DELETE FROM employee_transfers");
                jdbcTemplate.execute("DELETE FROM team_transfers");
                jdbcTemplate.execute("DELETE FROM teams");
                jdbcTemplate.execute("DELETE FROM employees");
                jdbcTemplate.execute("DELETE FROM departments");
                jdbcTemplate.execute("DELETE FROM organization_memberships");
                jdbcTemplate.execute("DELETE FROM daily_updates");
                jdbcTemplate.execute("DELETE FROM notifications");
                jdbcTemplate.execute("DELETE FROM legal_acceptances");
                jdbcTemplate.execute("DELETE FROM user_profiles");
                jdbcTemplate.execute("DELETE FROM users");
                jdbcTemplate.execute("DELETE FROM organizations");

                String suffixAlpha = UUID.randomUUID().toString().substring(0, 8);
                alphaOrgName = "Org Alpha " + suffixAlpha;
                alphaFullName = "User Alpha " + suffixAlpha;
                alphaEmail = "alpha_" + suffixAlpha + "@testisolation.org";
                alphaPassword = "AlphaPwd" + suffixAlpha + "!";

                String suffixBeta = UUID.randomUUID().toString().substring(0, 8);
                betaOrgName = "Org Beta " + suffixBeta;
                betaFullName = "User Beta " + suffixBeta;
                betaEmail = "beta_" + suffixBeta + "@testisolation.org";
                betaPassword = "BetaPwd" + suffixBeta + "!";

                projectAlphaName = "Project Alpha " + suffixAlpha;
                taskAlphaTitle = "Task Alpha " + suffixAlpha;
                projectBetaName = "Project Beta " + suffixBeta;
                taskBetaTitle = "Task Beta " + suffixBeta;

                // 1. Create Organization Alpha & User Alpha
                orgAlpha = organizationRepository.save(Organization.builder()
                                .name(alphaOrgName)
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                userAlpha = userRepository.save(User.builder()
                                .fullName(alphaFullName)
                                .email(alphaEmail)
                                .passwordHash(passwordEncoder.encode(alphaPassword))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgAlpha)
                                .user(userAlpha)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                // 2. Create Organization Beta & User Beta
                orgBeta = organizationRepository.save(Organization.builder()
                                .name(betaOrgName)
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                userBeta = userRepository.save(User.builder()
                                .fullName(betaFullName)
                                .email(betaEmail)
                                .passwordHash(passwordEncoder.encode(betaPassword))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgBeta)
                                .user(userBeta)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                // 3. Create isolated records in Alpha
                projectAlpha = projectRepository.save(Project.builder()
                                .organization(orgAlpha)
                                .owner(userAlpha)
                                .name(projectAlphaName)
                                .status(ProjectStatus.ACTIVE)
                                .build());

                taskRepository.save(Task.builder()
                                .organization(orgAlpha)
                                .project(projectAlpha)
                                .creator(userAlpha)
                                .assignee(userAlpha)
                                .title(taskAlphaTitle)
                                .priority(TaskPriority.HIGH)
                                .status(TaskStatus.IN_PROGRESS)
                                .build());

                // 4. Create isolated records in Beta
                projectBeta = projectRepository.save(Project.builder()
                                .organization(orgBeta)
                                .owner(userBeta)
                                .name(projectBetaName)
                                .status(ProjectStatus.ACTIVE)
                                .build());

                taskBeta = taskRepository.save(Task.builder()
                                .organization(orgBeta)
                                .project(projectBeta)
                                .creator(userBeta)
                                .assignee(userBeta)
                                .title(taskBetaTitle)
                                .priority(TaskPriority.MEDIUM)
                                .status(TaskStatus.TODO)
                                .build());

                // Login as User Alpha
                MvcResult resAlpha = mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"" + alphaEmail + "\",\"password\":\"" + alphaPassword + "\"}"))
                                .andExpect(status().isOk())
                                .andReturn();
                sessionAlpha = (MockHttpSession) resAlpha.getRequest().getSession(false);

                // Login as User Beta
                MvcResult resBeta = mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"" + betaEmail + "\",\"password\":\"" + betaPassword + "\"}"))
                                .andExpect(status().isOk())
                                .andReturn();
                sessionBeta = (MockHttpSession) resBeta.getRequest().getSession(false);
        }

        @Test
        @DisplayName("User Alpha must only see Organization Alpha data and metrics")
        void testUserAlphaIsolation() throws Exception {
                mockMvc.perform(get("/api/dashboard/summary").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.userProfile.activeOrganizationName").value(alphaOrgName))
                                .andExpect(jsonPath("$.data.kpis.activeProjects").value(1))
                                .andExpect(jsonPath("$.data.kpis.openTasks").value(1))
                                .andExpect(jsonPath("$.data.projects", hasSize(1)))
                                .andExpect(jsonPath("$.data.projects[0].name").value(projectAlphaName))
                                .andExpect(jsonPath("$.data.myTasks", hasSize(1)))
                                .andExpect(jsonPath("$.data.myTasks[0].title").value(taskAlphaTitle));
        }

        @Test
        @DisplayName("User Beta must only see Organization Beta data and metrics")
        void testUserBetaIsolation() throws Exception {
                mockMvc.perform(get("/api/dashboard/summary").session(sessionBeta))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.userProfile.activeOrganizationName").value(betaOrgName))
                                .andExpect(jsonPath("$.data.kpis.activeProjects").value(1))
                                .andExpect(jsonPath("$.data.kpis.openTasks").value(1))
                                .andExpect(jsonPath("$.data.projects", hasSize(1)))
                                .andExpect(jsonPath("$.data.projects[0].name").value(projectBetaName))
                                .andExpect(jsonPath("$.data.myTasks", hasSize(1)))
                                .andExpect(jsonPath("$.data.myTasks[0].title").value(taskBetaTitle));
        }

        @Test
        @DisplayName("User Alpha cannot assign a task to Project Beta belonging to another organization")
        void testCrossOrganizationTaskCreationRejected() throws Exception {
                String json = "{\"title\":\"Malicious Cross-Org Task\",\"projectId\":\"" + projectBeta.getId()
                                + "\",\"priority\":\"HIGH\"}";

                mockMvc.perform(post("/api/dashboard/tasks")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.success").value(false))
                                .andExpect(jsonPath("$.message",
                                                containsString("Project not found in this organization")));
        }

        @Test
        @DisplayName("User Alpha cannot view Project Beta overview, tasks, documents, or activity")
        void testCrossOrganizationProjectAccessRejected() throws Exception {
                mockMvc.perform(get("/api/projects/" + projectBeta.getId() + "/overview")
                                .session(sessionAlpha))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message",
                                                containsString("Project not found in this organization")));

                mockMvc.perform(get("/api/projects/" + projectBeta.getId() + "/tasks")
                                .session(sessionAlpha))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message",
                                                containsString("Project not found in this organization")));

                mockMvc.perform(get("/api/projects/" + projectBeta.getId() + "/documents")
                                .session(sessionAlpha))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message",
                                                containsString("Project not found in this organization")));

                mockMvc.perform(get("/api/projects/" + projectBeta.getId() + "/activity")
                                .session(sessionAlpha))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message",
                                                containsString("Project not found in this organization")));
        }

        @Test
        @DisplayName("User Alpha cannot toggle completion of Task Beta belonging to another organization")
        void testCrossOrganizationTaskToggleRejected() throws Exception {
                mockMvc.perform(patch("/api/dashboard/tasks/" + taskBeta.getId() + "/toggle")
                                .with(csrf())
                                .session(sessionAlpha))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message",
                                                containsString("Task does not belong to the active organization")));

                Task unchanged = taskRepository.findById(taskBeta.getId()).orElseThrow();
                assertThat(unchanged.getStatus()).isEqualTo(TaskStatus.TODO);
        }

        @Test
        @DisplayName("User Alpha cannot move Task Beta belonging to another organization")
        void testCrossOrganizationTaskMoveRejected() throws Exception {
                mockMvc.perform(patch("/api/dashboard/tasks/" + taskBeta.getId() + "/move")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"targetColumn\":\"NEXT\"}"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message",
                                                containsString("Task does not belong to the active organization")));
        }

        @Test
        @DisplayName("User Alpha can view own project overview, tasks, documents, and activity")
        void testOwnOrganizationProjectAccessAllowed() throws Exception {
                mockMvc.perform(get("/api/projects/" + projectAlpha.getId() + "/overview")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.title").value(projectAlphaName));

                mockMvc.perform(get("/api/projects/" + projectAlpha.getId() + "/tasks")
                                .session(sessionAlpha))
                                .andExpect(status().isOk());

                mockMvc.perform(get("/api/projects/" + projectAlpha.getId() + "/documents")
                                .session(sessionAlpha))
                                .andExpect(status().isOk());

                mockMvc.perform(get("/api/projects/" + projectAlpha.getId() + "/activity")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.title").value(projectAlphaName));
        }

        @Test
        @DisplayName("switch-organization rejects non-member org and isolates active org data after valid switch")
        void testSwitchOrganizationIsolation() throws Exception {
                // User Alpha is not a member of orgBeta -> 403 Forbidden
                mockMvc.perform(post("/api/auth/switch-organization")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"organizationId\":\"" + orgBeta.getId() + "\"}"))
                                .andExpect(status().isForbidden());

                // Grant User Alpha membership in orgBeta, then switch
                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgBeta)
                                .user(userAlpha)
                                .role(MembershipRole.MEMBER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                mockMvc.perform(post("/api/auth/switch-organization")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"organizationId\":\"" + orgBeta.getId() + "\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.organizationId").value(orgBeta.getId().toString()))
                                .andExpect(jsonPath("$.data.active").value(true));

                // After switching to orgBeta, projectAlpha from orgAlpha is no longer accessible
                mockMvc.perform(get("/api/projects/" + projectAlpha.getId() + "/overview")
                                .session(sessionAlpha))
                                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("PERSONAL tenant isolates its data from organization tenants")
        void testPersonalTenantIsolation() throws Exception {
                Organization personalOrg = organizationRepository.save(Organization.builder()
                                .name("Alpha Personal")
                                .accountType("PERSONAL")
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(personalOrg)
                                .user(userAlpha)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                mockMvc.perform(post("/api/auth/switch-organization")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"organizationId\":\"" + personalOrg.getId() + "\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.data.accountType").value("PERSONAL"));

                // Organization Alpha's project is not accessible from Alpha's PERSONAL tenant
                mockMvc.perform(get("/api/projects/" + projectAlpha.getId() + "/overview")
                                .session(sessionAlpha))
                                .andExpect(status().isBadRequest());

                // Organization Beta's user cannot switch to Alpha's PERSONAL tenant
                mockMvc.perform(post("/api/auth/switch-organization")
                                .with(csrf())
                                .session(sessionBeta)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"organizationId\":\"" + personalOrg.getId() + "\"}"))
                                .andExpect(status().isForbidden());
        }
}
