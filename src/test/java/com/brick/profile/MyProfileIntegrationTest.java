package com.brick.profile;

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
import com.brick.profile.repository.*;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class MyProfileIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private UserSessionRepository sessionRepository;
    @Autowired private UserSecurityEventRepository securityEventRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;
    private User memberUser;
    private User adminUser;
    private Employee memberEmp;
    private MockHttpSession memberSession;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(Organization.builder()
                .name("Profile Test Org " + suffix)
                .status(OrganizationStatus.ACTIVE)
                .build());

        adminUser = userRepository.save(User.builder()
                .email("prof_admin_" + suffix + "@brick.app")
                .fullName("Alex Admin")
                .passwordHash(passwordEncoder.encode("Secret123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(adminUser)
                .role(MembershipRole.OWNER)
                .status(MembershipStatus.ACTIVE)
                .build());

        memberUser = userRepository.save(User.builder()
                .email("prof_member_" + suffix + "@brick.app")
                .fullName("Jane Designer")
                .passwordHash(passwordEncoder.encode("Secret123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(memberUser)
                .role(MembershipRole.MEMBER)
                .status(MembershipStatus.ACTIVE)
                .build());

        memberEmp = employeeRepository.save(Employee.builder()
                .organization(org)
                .user(memberUser)
                .employeeIdNumber("BRK-PROF-" + suffix.toUpperCase())
                .fullName("Jane Designer")
                .firstName("Jane")
                .lastName("Designer")
                .initials("JD")
                .email(memberUser.getEmail())
                .jobTitle("Senior UI/UX Designer")
                .departmentName("Design Department")
                .employmentType("Full-time")
                .joiningDate(LocalDate.of(2025, 3, 12))
                .status("ACTIVE")
                .build());

        Project p = projectRepository.save(Project.builder()
                .organization(org)
                .name("Design System Revamp")
                .owner(memberUser)
                .status(ProjectStatus.ACTIVE)
                .progress(65)
                .dueDate(LocalDate.now().plusDays(14))
                .build());

        taskRepository.save(Task.builder()
                .organization(org)
                .project(p)
                .title("Finalize design tokens")
                .assignee(memberUser)
                .creator(adminUser)
                .priority(TaskPriority.HIGH)
                .status(TaskStatus.COMPLETED)
                .build());
        taskRepository.save(Task.builder()
                .organization(org)
                .project(p)
                .title("Build My Profile UI")
                .assignee(memberUser)
                .creator(adminUser)
                .priority(TaskPriority.MEDIUM)
                .status(TaskStatus.IN_PROGRESS)
                .dueDate(LocalDate.now().plusDays(3))
                .build());

        memberSession = loginAs(memberUser.getEmail(), "Secret123!", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/126.0.0.0");
        adminSession = loginAs(adminUser.getEmail(), "Secret123!", "Mozilla/5.0 (Macintosh; Intel Mac OS X) Safari/605.1.15");
    }

    @AfterEach
    void tearDown() {
        securityEventRepository.deleteAll();
        sessionRepository.deleteAll();
        auditLogRepository.deleteAll();
    }

    private MockHttpSession loginAs(String email, String password, String userAgent) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .header("User-Agent", userAgent)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"%s\"}", email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Should enforce auth on /api/me/** and serve /pages/profile-page/profile.html publicly")
    void testAuthAndRouteAvailability() throws Exception {
        mockMvc.perform(get("/api/me/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/security/sessions")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/pages/profile-page/profile.html")).andExpect(status().isOk());
        mockMvc.perform(get("/pages/profile/profile.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pages/profile-page/profile.html"));
        mockMvc.perform(get("/profile")).andExpect(status().isOk()).andExpect(forwardedUrl("/pages/profile-page/profile.html"));
    }

    @Test
    @DisplayName("Should load authenticated user's profile, real work stats, enforce name policy, and audit updates")
    void testProfileReadEditAndWorkStats() throws Exception {
        mockMvc.perform(get("/api/me/profile").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workEmail").value(memberUser.getEmail()))
                .andExpect(jsonPath("$.data.employeeCode").value(memberEmp.getEmployeeIdNumber()))
                .andExpect(jsonPath("$.data.permissions.canEditName").value(false))
                .andExpect(jsonPath("$.data.shareProfileUrl").value("/workspace/employees/" + memberEmp.getId()));

        mockMvc.perform(get("/api/me/overview").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stats.assignedProjects").value(1))
                .andExpect(jsonPath("$.data.stats.assignedTasks").value(2))
                .andExpect(jsonPath("$.data.stats.completedTasks").value(1));

        // Non-admin attempting legal name edit must be rejected (403)
        mockMvc.perform(put("/api/me/profile")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Hacked\",\"lastName\":\"Name\"}"))
                .andExpect(status().isForbidden());

        // Non-admin editing personal details + address + emergency contact succeeds and is audited
        String updatePayload = """
                {
                  "displayName": "Jane D.",
                  "personalEmail": "jane.personal@example.com",
                  "phoneNumber": "+91 98765 43210",
                  "bio": "Product designer building Brick.",
                  "address": {
                    "streetAddress": "42 Design Lane",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "country": "India",
                    "postalCode": "560001"
                  },
                  "emergencyContact": {
                    "contactName": "Sam Designer",
                    "relationship": "Spouse",
                    "phoneNumber": "+91 90000 11111"
                  }
                }
                """;
        mockMvc.perform(put("/api/me/profile")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("Jane D."))
                .andExpect(jsonPath("$.data.personalEmail").value("jane.personal@example.com"))
                .andExpect(jsonPath("$.data.address.city").value("Bengaluru"))
                .andExpect(jsonPath("$.data.emergencyContact.contactName").value("Sam Designer"));

        assertThat(auditLogRepository.findAll())
                .anyMatch(a -> "UPDATE_MY_PROFILE".equals(a.getAction()) && memberUser.getEmail().equals(a.getActorEmail()));
    }

    @Test
    @DisplayName("Should validate and store PNG avatar and expose avatarUrl on /api/auth/me")
    void testAvatarUploadAndRemoval() throws Exception {
        MockMultipartFile svgFile = new MockMultipartFile(
                "file", "evil.svg", "image/svg+xml", "<svg></svg>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/me/profile/avatar").file(svgFile).session(memberSession).with(csrf()))
                .andExpect(status().isBadRequest());

        byte[] validPng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D};
        MockMultipartFile pngFile = new MockMultipartFile("file", "avatar.png", "image/png", validPng);

        MvcResult res = mockMvc.perform(multipart("/api/me/profile/avatar").file(pngFile).session(memberSession).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.avatarUrl").isNotEmpty())
                .andReturn();
        assertThat(res.getResponse().getContentAsString()).contains("/uploads/avatars/");

        mockMvc.perform(get("/api/auth/me").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.avatarUrl").isNotEmpty());

        mockMvc.perform(delete("/api/me/profile/avatar").session(memberSession).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.avatarUrl").doesNotExist());
    }

    @Test
    @DisplayName("Should manage professional credentials, preferences, password change, and revoke other active sessions")
    void testProfessionalPreferencesAndSecuritySessions() throws Exception {
        // Skill CRUD scoped to self
        MvcResult skillRes = mockMvc.perform(post("/api/me/professional/skills")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillName\":\"Figma\",\"proficiencyLevel\":\"EXPERT\",\"yearsOfExperience\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skillName").value("Figma"))
                .andReturn();

        String body = skillRes.getResponse().getContentAsString();
        String skillId = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        // Another user (admin) cannot delete member's skill
        mockMvc.perform(delete("/api/me/professional/skills/" + skillId).session(adminSession).with(csrf()))
                .andExpect(status().isNotFound());

        // Preferences save
        mockMvc.perform(put("/api/me/preferences")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"theme\":\"dark\",\"language\":\"English\",\"timezone\":\"Asia/Kolkata\",\"dateFormat\":\"DD/MM/YYYY\",\"timeFormat\":\"24h\",\"firstDayOfWeek\":\"Monday\",\"calendarView\":\"week\",\"defaultCalendar\":\"brick\",\"desktopNotifications\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.theme").value("dark"))
                .andExpect(jsonPath("$.data.timeFormat").value("24h"));

        // Second login for member -> 2 active sessions; revoking the older one invalidates it immediately
        MockHttpSession secondSession = loginAs(memberUser.getEmail(), "Secret123!", "Mozilla/5.0 (Linux; Android 14) EdG/126.0.0.0");

        mockMvc.perform(get("/api/me/security/sessions").session(secondSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        // Revoke other sessions with wrong password must fail
        mockMvc.perform(post("/api/me/security/sessions/revoke-others")
                        .session(secondSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"WrongPass!\"}"))
                .andExpect(status().isBadRequest());

        // Revoke other sessions with valid password succeeds
        mockMvc.perform(post("/api/me/security/sessions/revoke-others")
                        .session(secondSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Secret123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revokedCount").value(1));

        // First session is now rejected by ProfileSessionFilter with 401
        mockMvc.perform(get("/api/me/profile").session(memberSession))
                .andExpect(status().isUnauthorized());

        // Change password on active secondSession and check login history
        mockMvc.perform(post("/api/me/security/change-password")
                        .session(secondSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Secret123!\",\"newPassword\":\"UpdatedPass2026!\",\"confirmPassword\":\"UpdatedPass2026!\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/me/security/login-history").session(secondSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        // Deactivated employee is blocked from accessing My Profile
        memberEmp.setStatus("DEACTIVATED");
        employeeRepository.save(memberEmp);
        mockMvc.perform(get("/api/me/profile").session(secondSession))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PUT /api/me/profile handles blank optionals and returns field-level errors on invalid inputs")
    void testProfileUpdateEdgeCasesAndFieldErrors() throws Exception {
        // 1. dateOfBirth as "" -> accepted as null
        mockMvc.perform(put("/api/me/profile")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dateOfBirth\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 2. dateOfBirth in wrong format -> 400 with errors.dateOfBirth
        mockMvc.perform(put("/api/me/profile")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dateOfBirth\":\"19-12-2000\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.dateOfBirth").exists());

        // 3. address and emergencyContact as null -> 200
        mockMvc.perform(put("/api/me/profile")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"address\":null,\"emergencyContact\":null}"))
                .andExpect(status().isOk());

        // 4. address and emergencyContact as empty strings -> 200 (treated as null via Jackson config)
        mockMvc.perform(put("/api/me/profile")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"address\":\"\",\"emergencyContact\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 5. address and emergencyContact as wrong JSON type -> 400 naming the field
        mockMvc.perform(put("/api/me/profile")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"address\":123,\"emergencyContact\":\"bad\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.address").exists());

        // 6. unknown properties -> ignored (200)
        mockMvc.perform(put("/api/me/profile")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unknownField\":\"abc\"}"))
                .andExpect(status().isOk());

        // 7. Service-layer field validation returns { success:false, errors:{ field: msg } }
        mockMvc.perform(put("/api/me/profile")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gender\":\"Invalid\",\"phoneNumber\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.gender").exists())
                .andExpect(jsonPath("$.errors.phoneNumber").exists());
    }
}
