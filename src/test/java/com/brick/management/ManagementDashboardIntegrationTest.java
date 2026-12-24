package com.brick.management;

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
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class ManagementDashboardIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private ProjectRepository projectRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void returnsPlatformCountsOrganizationsAndSizeBreakdown() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userRepository.save(User.builder()
                .email("mgmt_" + suffix + "@brick.test")
                .fullName("Mgmt User " + suffix)
                .passwordHash("hash")
                .status(UserStatus.ACTIVE)
                .build());

        organizationRepository.save(Organization.builder()
                .name("Mgmt Org " + suffix)
                .accountType("ORGANIZATION")
                .industry("Information Technology")
                .build());

        organizationRepository.save(Organization.builder()
                .name("Mgmt Personal " + suffix)
                .accountType("PERSONAL")
                .build());

        mockMvc.perform(get("/api/management/dashboard")
                        .with(req -> { req.setRemoteAddr("127.0.0.1"); return req; }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalUsers", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.totalOrganizations", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.data.organizationAccounts", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.personalAccounts", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.organizationsBySize[*].label", hasItem("Personal (1)")))
                .andExpect(jsonPath("$.data.organizations[*].name", hasItem("Mgmt Org " + suffix)));
    }

    @Test
    void suspendsAndUnsuspendsOrganizationAndUser() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.save(User.builder()
                .email("susp_" + suffix + "@brick.test")
                .fullName("Susp User " + suffix)
                .passwordHash("hash")
                .status(UserStatus.ACTIVE)
                .build());

        Organization org = organizationRepository.save(Organization.builder()
                .name("Susp Org " + suffix)
                .accountType("ORGANIZATION")
                .build());

        mockMvc.perform(post("/api/management/organizations/" + org.getId() + "/suspend")
                        .with(csrf())
                        .with(req -> { req.setRemoteAddr("127.0.0.1"); return req; }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        assertThat(organizationRepository.findById(org.getId()).orElseThrow().getStatus())
                .isEqualTo(OrganizationStatus.SUSPENDED);

        mockMvc.perform(post("/api/management/organizations/" + org.getId() + "/unsuspend")
                        .with(csrf())
                        .with(req -> { req.setRemoteAddr("127.0.0.1"); return req; }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        assertThat(organizationRepository.findById(org.getId()).orElseThrow().getStatus())
                .isEqualTo(OrganizationStatus.ACTIVE);

        mockMvc.perform(post("/api/management/users/" + user.getId() + "/suspend")
                        .with(csrf())
                        .with(req -> { req.setRemoteAddr("127.0.0.1"); return req; }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        assertThat(userRepository.findById(user.getId()).orElseThrow().getStatus())
                .isEqualTo(UserStatus.SUSPENDED);

        mockMvc.perform(post("/api/management/users/" + user.getId() + "/unsuspend")
                        .with(csrf())
                        .with(req -> { req.setRemoteAddr("127.0.0.1"); return req; }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        assertThat(userRepository.findById(user.getId()).orElseThrow().getStatus())
                .isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void deletesOrganizationAndAllRelatedData() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        User soloUser = userRepository.save(User.builder()
                .email("solo_" + suffix + "@brick.test")
                .fullName("Solo User " + suffix)
                .passwordHash("hash")
                .status(UserStatus.ACTIVE)
                .build());

        User multiUser = userRepository.save(User.builder()
                .email("multi_" + suffix + "@brick.test")
                .fullName("Multi User " + suffix)
                .passwordHash("hash")
                .status(UserStatus.ACTIVE)
                .build());

        Organization targetOrg = organizationRepository.save(Organization.builder()
                .name("Delete Org " + suffix)
                .accountType("ORGANIZATION")
                .build());

        Organization otherOrg = organizationRepository.save(Organization.builder()
                .name("Keep Org " + suffix)
                .accountType("PERSONAL")
                .build());

        membershipRepository.save(OrganizationMembership.builder()
                .organization(targetOrg).user(soloUser).role(MembershipRole.OWNER).status(MembershipStatus.ACTIVE).build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(targetOrg).user(multiUser).role(MembershipRole.MEMBER).status(MembershipStatus.ACTIVE).build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(otherOrg).user(multiUser).role(MembershipRole.OWNER).status(MembershipStatus.ACTIVE).build());

        Project project = projectRepository.save(Project.builder()
                .organization(targetOrg)
                .name("Delete Project " + suffix)
                .projectCode("DEL-" + suffix.substring(0, 4).toUpperCase())
                .description("Will be deleted")
                .status(ProjectStatus.ACTIVE)
                .build());

        mockMvc.perform(delete("/api/management/organizations/" + targetOrg.getId())
                        .with(csrf())
                        .with(req -> { req.setRemoteAddr("127.0.0.1"); return req; }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertThat(organizationRepository.findById(targetOrg.getId())).isEmpty();
        assertThat(projectRepository.findById(project.getId())).isEmpty();
        assertThat(userRepository.findById(soloUser.getId())).isEmpty();
        assertThat(userRepository.findById(multiUser.getId())).isPresent();
        assertThat(organizationRepository.findById(otherOrg.getId())).isPresent();
    }
}
