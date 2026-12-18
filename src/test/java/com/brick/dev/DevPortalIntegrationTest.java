package com.brick.dev;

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
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class DevPortalIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;
    private User ownerUser;
    private MockHttpSession ownerSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(Organization.builder()
                .name("Dev Portal Org " + suffix)
                .status(OrganizationStatus.ACTIVE)
                .build());
        ownerUser = userRepository.save(User.builder()
                .email("dev_owner_" + suffix + "@brick.app")
                .fullName("Dev Owner")
                .passwordHash(passwordEncoder.encode("Secret123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(ownerUser)
                .role(MembershipRole.OWNER)
                .status(MembershipStatus.ACTIVE)
                .build());

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"Secret123!\"}", ownerUser.getEmail())))
                .andExpect(status().isOk())
                .andReturn();
        ownerSession = (MockHttpSession) login.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Should allow public access to dev portal endpoints without prior login")
    void testUnauthenticatedDevPortalEndpoints() throws Exception {
        mockMvc.perform(get("/api/dev/tables"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray());

        mockMvc.perform(get("/api/dev/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/dev/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("CONNECTED"));

        mockMvc.perform(post("/api/dev/login-as/" + ownerUser.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.authenticated").value(true));
    }

    @Test
    @DisplayName("Should retrieve database tables, users, overview, and login-as when signed in as Owner")
    void testAuthenticatedDevPortalEndpoints() throws Exception {
        mockMvc.perform(get("/api/dev/tables").session(ownerSession).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray());

        mockMvc.perform(get("/api/dev/users").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/dev/overview").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("CONNECTED"));

        mockMvc.perform(post("/api/dev/login-as/" + ownerUser.getId())
                        .session(ownerSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.authenticated").value(true));
    }

    @Test
    @DisplayName("Should resolve seeded default passwords and allow setting a known dev password")
    void testSetAndResolveKnownDevPassword() throws Exception {
        String seedEmail = "seeded_dev_" + UUID.randomUUID().toString().substring(0, 8) + "@halulo.brick.app";
        userRepository.save(User.builder()
                .email(seedEmail)
                .fullName("Seeded User")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .status(UserStatus.ACTIVE)
                .build());

        mockMvc.perform(get("/api/dev/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.email=='" + ownerUser.getEmail() + "')].passwordKnown").value(false))
                .andExpect(jsonPath("$.data[?(@.email=='" + seedEmail + "')].passwordKnown").value(true))
                .andExpect(jsonPath("$.data[?(@.email=='" + seedEmail + "')].unhashedPasswordNote").value("Password123!"));

        mockMvc.perform(post("/api/dev/users/" + ownerUser.getId() + "/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"short\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/dev/users/" + ownerUser.getId() + "/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"DevPass99!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passwordKnown").value(true))
                .andExpect(jsonPath("$.data.unhashedPasswordNote").value("DevPass99!"));

        mockMvc.perform(get("/api/dev/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.email=='" + ownerUser.getEmail() + "')].passwordKnown").value(true))
                .andExpect(jsonPath("$.data[?(@.email=='" + ownerUser.getEmail() + "')].unhashedPasswordNote").value("DevPass99!"));

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"DevPass99!\"}", ownerUser.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authenticated").value(true));
    }

    @Test
    @DisplayName("Should include resolved Department Head, Team Lead, and Member hierarchy roles in /api/dev/users")
    void testDevUsersIncludeHierarchyRoles() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        User headUser = userRepository.save(User.builder()
                .email("head_" + suffix + "@brick.app")
                .fullName("John Head")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .status(UserStatus.ACTIVE)
                .build());
        User leadUser = userRepository.save(User.builder()
                .email("lead_" + suffix + "@brick.app")
                .fullName("Alex Lead")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .status(UserStatus.ACTIVE)
                .build());
        User devUser = userRepository.save(User.builder()
                .email("dev_" + suffix + "@brick.app")
                .fullName("Liam Dev")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .status(UserStatus.ACTIVE)
                .build());

        for (User u : new User[]{headUser, leadUser, devUser}) {
            membershipRepository.save(OrganizationMembership.builder()
                    .organization(org)
                    .user(u)
                    .role(MembershipRole.MEMBER)
                    .status(MembershipStatus.ACTIVE)
                    .build());
        }

        Employee headEmp = createEmp(headUser, "DH-" + suffix, "VP Engineering");
        Employee leadEmp = createEmp(leadUser, "TL-" + suffix, "Tech Lead");
        Employee devEmp = createEmp(devUser, "DV-" + suffix, "Product Designer");

        MvcResult deptRes = mockMvc.perform(post("/api/departments")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Engineering-%s",
                                  "description": "Eng Dept",
                                  "departmentHeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "memberIds": ["%s", "%s"]
                                }
                                """.formatted(suffix, headEmp.getId(), leadEmp.getId(), devEmp.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        String deptId = JsonPath.read(deptRes.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/teams")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Backend-%s",
                                  "description": "Backend Squad",
                                  "departmentId": "%s",
                                  "teamLeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "members": [{"employeeId": "%s", "memberRole": "Core Contributor"}]
                                }
                                """.formatted(suffix, deptId, leadEmp.getId(), devEmp.getId())))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/dev/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.email=='" + ownerUser.getEmail() + "')].hierarchyRole").value(hasItem("Workspace Owner")))
                .andExpect(jsonPath("$.data[?(@.email=='" + headUser.getEmail() + "')].hierarchyRole").value(hasItem("Department Head")))
                .andExpect(jsonPath("$.data[?(@.email=='" + leadUser.getEmail() + "')].hierarchyRole").value(hasItem("Team Lead")))
                .andExpect(jsonPath("$.data[?(@.email=='" + devUser.getEmail() + "')].hierarchyRole").value(hasItem("Core Contributor")))
                .andExpect(jsonPath("$.data[?(@.email=='" + leadUser.getEmail() + "')].displayRole").value(hasItem("Team Lead · Backend-" + suffix)));
    }

    private Employee createEmp(User u, String code, String title) {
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
                .roleTitle("Employee")
                .employmentType("Full-time")
                .workLocation("Remote")
                .joiningDate(LocalDate.now())
                .status("ACTIVE")
                .build());
    }
}
