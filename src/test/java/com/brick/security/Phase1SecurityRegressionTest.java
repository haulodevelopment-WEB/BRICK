package com.brick.security;

import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class Phase1SecurityRegressionTest {

    @Autowired private WebApplicationContext context;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String tag = UUID.randomUUID().toString().substring(0, 8);
        Organization org = organizationRepository.save(Organization.builder()
                .name("Phase1 Security Org " + tag)
                .status(OrganizationStatus.ACTIVE)
                .build());
        User user = userRepository.save(User.builder()
                .email("sec_" + tag + "@brick.test")
                .fullName("Sec Tester")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(user)
                .role(MembershipRole.OWNER)
                .status(MembershipStatus.ACTIVE)
                .build());

        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        session = (MockHttpSession) loginRes.getRequest().getSession(false);
    }

    @Test
    @DisplayName("AUDIT-002: Authenticated /api/** mutations reject missing CSRF token with 403 and accept valid CSRF token")
    void enforcesCsrfOnAuthenticatedApiMutations() throws Exception {
        // Missing CSRF token -> 403 Forbidden
        mockMvc.perform(post("/api/tasks")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Missing CSRF\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/me/preferences")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"theme\":\"light\"}"))
                .andExpect(status().isForbidden());

        // Obtain real XSRF-TOKEN cookie from GET and replay via header
        MvcResult csrfRes = mockMvc.perform(get("/api/auth/csrf").session(session))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = csrfRes.getResponse().getCookie("XSRF-TOKEN");
        String xsrfValue = xsrfCookie != null ? xsrfCookie.getValue() : null;
        if (xsrfValue == null) {
            for (String h : csrfRes.getResponse().getHeaders("Set-Cookie")) {
                if (h.contains("XSRF-TOKEN=")) {
                    xsrfValue = h.replaceAll(".*XSRF-TOKEN=([^;]+).*", "$1");
                }
            }
        }
        assertThat(xsrfValue).as("headers=%s body=%s", csrfRes.getResponse().getHeaderNames(), csrfRes.getResponse().getContentAsString()).isNotBlank();

        mockMvc.perform(put("/api/me/preferences")
                        .session(session)
                        .cookie(new Cookie("XSRF-TOKEN", xsrfValue))
                        .header("X-XSRF-TOKEN", xsrfValue)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"theme\":\"light\"}"))
                .andExpect(status().isOk());

        // Spring Security .with(csrf()) also succeeds
        mockMvc.perform(post("/api/tasks")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"With CSRF\"}"))
                .andExpect(status().isCreated());
    }
}
