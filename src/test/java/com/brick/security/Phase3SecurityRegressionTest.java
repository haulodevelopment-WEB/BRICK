package com.brick.security;

import com.brick.employee.entity.Department;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class Phase3SecurityRegressionTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockHttpSession createAndLoginOwner(MockMvc mockMvc, String suffix) throws Exception {
        Organization org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Phase3 Org " + suffix)
                .build());
        String email = "p3_" + suffix + "@brick.test";
        User user = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .fullName("Owner " + suffix)
                .passwordHash(passwordEncoder.encode("SecretPass123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(user)
                .role(MembershipRole.OWNER)
                .status(MembershipStatus.ACTIVE)
                .build());

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"SecretPass123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession();
    }

    @Test
    @DisplayName("AUDIT-006: Daily update attachments reject javascript: URLs and uploads enforce org isolation")
    void uploadAccessIsOrgScopedAndUnsafeAttachmentSchemesRejected() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        String suffixA = UUID.randomUUID().toString().substring(0, 8);
        String suffixB = UUID.randomUUID().toString().substring(0, 8);
        MockHttpSession sessionA = createAndLoginOwner(mockMvc, suffixA);
        MockHttpSession sessionB = createAndLoginOwner(mockMvc, suffixB);

        Organization orgA = organizationRepository.findAll().stream()
                .filter(o -> ("Phase3 Org " + suffixA).equals(o.getName()))
                .findFirst().orElseThrow();

        String fileName = "team_" + suffixA + ".png";
        Path uploadDir = Paths.get("uploads", "teams").toAbsolutePath().normalize();
        Files.createDirectories(uploadDir);
        Path tempFile = uploadDir.resolve(fileName);
        Files.write(tempFile, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
        try {
            Department deptA = departmentRepository.save(Department.builder()
                    .organization(orgA)
                    .departmentCode("DP-" + suffixA.substring(0, 6).toUpperCase())
                    .name("Dept " + suffixA)
                    .status("ACTIVE")
                    .visibility("ORGANIZATION")
                    .allowTeamCreation(true)
                    .build());
            Team teamA = teamRepository.save(Team.builder()
                    .id(UUID.randomUUID())
                    .organization(orgA)
                    .department(deptA)
                    .code("TM-" + suffixA.substring(0, 6).toUpperCase())
                    .name("Team " + suffixA)
                    .description("Phase 3 team")
                    .logoUrl("/uploads/teams/" + fileName)
                    .status("ACTIVE")
                    .build());
            assertThat(teamA.getId()).isNotNull();

            // Same-org user can fetch the team asset
            mockMvc.perform(get("/uploads/teams/" + fileName).session(sessionA))
                    .andExpect(status().isOk());

            // Cross-org user is blocked
            mockMvc.perform(get("/uploads/teams/" + fileName).session(sessionB))
                    .andExpect(status().isForbidden());

            // Orphaned/unlinked upload file without DB ownership is denied
            String orphanName = "orphan_" + suffixA + ".png";
            Path orphanFile = uploadDir.resolve(orphanName);
            Files.write(orphanFile, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
            try {
                mockMvc.perform(get("/uploads/teams/" + orphanName).session(sessionA))
                        .andExpect(status().isForbidden());
            } finally {
                Files.deleteIfExists(orphanFile);
            }

            // Path traversal attempt is rejected
            mockMvc.perform(get("/uploads/teams/..secret.png").session(sessionA))
                    .andExpect(status().isBadRequest());

            Project projectA = projectRepository.save(Project.builder()
                    .id(UUID.randomUUID())
                    .organization(orgA)
                    .name("Project " + suffixA)
                    .status(ProjectStatus.ACTIVE)
                    .build());

            // Unsafe javascript: attachment URL is rejected
            mockMvc.perform(post("/api/projects/" + projectA.getId() + "/daily-updates")
                            .with(csrf())
                            .session(sessionA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "reportDate": "2026-12-11",
                                      "completedSummary": "Completed daily work",
                                      "attachments": [
                                        {"fileName": "xss.html", "fileUrl": "javascript:alert(1)"}
                                      ]
                                    }
                                    """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("https:// or /uploads/")));
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }
}
