package com.brick.project;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.task.entity.KanbanColumn;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class ProjectMilestoneIntegrationTest {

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
        private ProjectMilestoneRepository projectMilestoneRepository;

        @Autowired
        private TaskRepository taskRepository;

        @Autowired
        private ActivityEventRepository activityEventRepository;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

        private Organization orgAlpha;
        private User userAlpha;
        private Project projectAlpha;
        private MockHttpSession sessionAlpha;
        private MockHttpSession sessionBeta;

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
                jdbcTemplate.execute("DELETE FROM daily_updates");
                jdbcTemplate.execute("DELETE FROM notifications");
                jdbcTemplate.execute("DELETE FROM legal_acceptances");
                jdbcTemplate.execute("DELETE FROM user_profiles");
                jdbcTemplate.execute("DELETE FROM users");
                jdbcTemplate.execute("DELETE FROM organizations");

                String sA = UUID.randomUUID().toString().substring(0, 8);
                String sB = UUID.randomUUID().toString().substring(0, 8);

                orgAlpha = organizationRepository.save(Organization.builder()
                                .name("Milestone Org Alpha " + sA)
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                userAlpha = userRepository.save(User.builder()
                                .email("m_alpha_" + sA + "@brick.org")
                                .fullName("Alice Miller")
                                .passwordHash(passwordEncoder.encode("Secret123!"))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgAlpha)
                                .user(userAlpha)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                projectAlpha = projectRepository.save(Project.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .owner(userAlpha)
                                .name("Editorial Platform Redesign")
                                .description("Next generation publishing engine")
                                .status(ProjectStatus.ACTIVE)
                                .startDate(LocalDate.now(java.time.ZoneId.systemDefault()))
                                .build());

                Organization orgBeta = organizationRepository.save(Organization.builder()
                                .name("Milestone Org Beta " + sB)
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                User userBeta = userRepository.save(User.builder()
                                .email("m_beta_" + sB + "@brick.org")
                                .fullName("Bob Beta")
                                .passwordHash(passwordEncoder.encode("Secret123!"))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgBeta)
                                .user(userBeta)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                MvcResult loginResultA = mockMvc.perform(post("/api/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                                "{\"email\":\"%s\",\"password\":\"Secret123!\",\"organizationId\":\"%s\"}",
                                                userAlpha.getEmail(), orgAlpha.getId())))
                                .andExpect(status().isOk())
                                .andReturn();
                sessionAlpha = (MockHttpSession) loginResultA.getRequest().getSession(false);

                MvcResult loginResultB = mockMvc.perform(post("/api/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                                "{\"email\":\"%s\",\"password\":\"Secret123!\",\"organizationId\":\"%s\"}",
                                                userBeta.getEmail(), orgBeta.getId())))
                                .andExpect(status().isOk())
                                .andReturn();
                sessionBeta = (MockHttpSession) loginResultB.getRequest().getSession(false);
        }

        @Test
        @DisplayName("GET /api/projects/{projectId}/milestones returns empty list initially")
        void getProjectMilestonesInitiallyEmpty() throws Exception {
                mockMvc.perform(get("/api/projects/{projectId}/milestones", projectAlpha.getId())
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        @DisplayName("POST /api/projects/{projectId}/milestones creates milestone and persists to DB")
        void createMilestoneSuccess() throws Exception {
                String payload = """
                                {
                                    "name": "Design Phase 1",
                                    "seqNum": 1,
                                    "status": "CURRENT",
                                    "statusLabel": "In Progress",
                                    "dueDate": "2026-12-01",
                                    "description": "Wireframes and high-fidelity mockups"
                                }
                                """;

                mockMvc.perform(post("/api/projects/{projectId}/milestones", projectAlpha.getId())
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.id").isNotEmpty())
                                .andExpect(jsonPath("$.name", is("Design Phase 1")))
                                .andExpect(jsonPath("$.seqNum", is(1)))
                                .andExpect(jsonPath("$.code", is("01")))
                                .andExpect(jsonPath("$.status", is("CURRENT")))
                                .andExpect(jsonPath("$.statusLabel", is("In Progress")))
                                .andExpect(jsonPath("$.dueDate", is("2026-12-01")));

                List<ProjectMilestone> saved = projectMilestoneRepository
                                .findByProjectIdOrderBySeqNumAsc(projectAlpha.getId());
                assertThat(saved).hasSize(1);
                assertThat(saved.get(0).getName()).isEqualTo("Design Phase 1");
                assertThat(saved.get(0).getStatus()).isEqualTo(MilestoneStatus.CURRENT);

                List<ActivityEvent> events = activityEventRepository.findAll();
                assertThat(events).anyMatch(e -> e.getTitle().contains("added milestone"));
        }

        @Test
        @DisplayName("PATCH /api/projects/{projectId}/milestones/{milestoneId} updates milestone and marks completedAt")
        void updateMilestoneStatusAndCompletedAt() throws Exception {
                ProjectMilestone m = projectMilestoneRepository.save(ProjectMilestone.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .project(projectAlpha)
                                .seqNum(1)
                                .code("01")
                                .name("Discovery")
                                .status(MilestoneStatus.CURRENT)
                                .statusLabel("In Progress")
                                .build());

                String updatePayload = """
                                {
                                    "name": "Discovery & Research",
                                    "status": "COMPLETED"
                                }
                                """;

                mockMvc.perform(patch("/api/projects/{projectId}/milestones/{milestoneId}", projectAlpha.getId(),
                                m.getId())
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updatePayload))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.name", is("Discovery & Research")))
                                .andExpect(jsonPath("$.status", is("COMPLETED")))
                                .andExpect(jsonPath("$.statusLabel", is("Completed")))
                                .andExpect(jsonPath("$.completedAt").isNotEmpty());

                ProjectMilestone reloaded = projectMilestoneRepository.findById(m.getId()).orElseThrow();
                assertThat(reloaded.getName()).isEqualTo("Discovery & Research");
                assertThat(reloaded.getStatus()).isEqualTo(MilestoneStatus.COMPLETED);
                assertThat(reloaded.getCompletedAt()).isNotNull();
        }

        @Test
        @DisplayName("DELETE /api/projects/{projectId}/milestones/{milestoneId} deletes milestone and disassociates linked tasks")
        void deleteMilestoneSuccess() throws Exception {
                ProjectMilestone m = projectMilestoneRepository.save(ProjectMilestone.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .project(projectAlpha)
                                .seqNum(1)
                                .code("01")
                                .name("To Be Deleted")
                                .status(MilestoneStatus.UPCOMING)
                                .build());

                Task t = taskRepository.save(Task.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .project(projectAlpha)
                                .creator(userAlpha)
                                .title("Linked Task")
                                .priority(TaskPriority.MEDIUM)
                                .status(TaskStatus.TODO)
                                .kanbanColumn(KanbanColumn.NOW)
                                .milestone(m)
                                .build());

                mockMvc.perform(delete("/api/projects/{projectId}/milestones/{milestoneId}", projectAlpha.getId(),
                                m.getId())
                                .session(sessionAlpha)
                                .with(csrf()))
                                .andExpect(status().isNoContent());

                assertThat(projectMilestoneRepository.findById(m.getId())).isEmpty();

                Task taskReloaded = taskRepository.findById(t.getId()).orElseThrow();
                assertThat(taskReloaded.getMilestone()).isNull();
        }

        @Test
        @DisplayName("POST /api/projects/{projectId}/milestones/initialize-template initializes 9 standard lifecycle stages")
        void initializeLifecycleTemplateSeeds9Stages() throws Exception {
                mockMvc.perform(post("/api/projects/{projectId}/milestones/initialize-template", projectAlpha.getId())
                                .session(sessionAlpha)
                                .with(csrf()))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$", hasSize(9)))
                                .andExpect(jsonPath("$[0].name", is("Discovery")))
                                .andExpect(jsonPath("$[0].status", is("CURRENT")))
                                .andExpect(jsonPath("$[1].name", is("Design")))
                                .andExpect(jsonPath("$[1].status", is("UPCOMING")))
                                .andExpect(jsonPath("$[5].name", is("Review")))
                                .andExpect(jsonPath("$[5].status", is("UPCOMING")))
                                .andExpect(jsonPath("$[8].name", is("Post Launch")))
                                .andExpect(jsonPath("$[8].status", is("UPCOMING")));

                List<ProjectMilestone> milestones = projectMilestoneRepository
                                .findByProjectIdOrderBySeqNumAsc(projectAlpha.getId());
                assertThat(milestones).hasSize(9);
        }

        @Test
        @DisplayName("Cross-tenant isolation prevents accessing or modifying milestones across organizations")
        void milestoneMultiTenantIsolation() throws Exception {
                ProjectMilestone mAlpha = projectMilestoneRepository.save(ProjectMilestone.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .project(projectAlpha)
                                .seqNum(1)
                                .code("01")
                                .name("Alpha Milestone")
                                .status(MilestoneStatus.UPCOMING)
                                .build());

                // Beta user trying to access Alpha's project milestones
                mockMvc.perform(get("/api/projects/{projectId}/milestones", projectAlpha.getId())
                                .session(sessionBeta))
                                .andExpect(status().isNotFound());

                // Beta user trying to update Alpha's milestone
                mockMvc.perform(patch("/api/projects/{projectId}/milestones/{milestoneId}", projectAlpha.getId(),
                                mAlpha.getId())
                                .session(sessionBeta)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\": \"Hacked Name\"}"))
                                .andExpect(status().isNotFound());

                // Beta user trying to delete Alpha's milestone
                mockMvc.perform(delete("/api/projects/{projectId}/milestones/{milestoneId}", projectAlpha.getId(),
                                mAlpha.getId())
                                .session(sessionBeta)
                                .with(csrf()))
                                .andExpect(status().isNotFound());
        }
}
