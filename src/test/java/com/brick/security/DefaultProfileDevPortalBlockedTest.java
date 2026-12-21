package com.brick.security;

import com.brick.BrickApplication;
import com.brick.calendar.config.GoogleCalendarProperties;
import com.brick.calendar.security.TokenEncryptionService;
import com.brick.dev.controller.DevPortalController;
import com.brick.dev.service.DevPortalService;
import com.brick.dev.service.WorkspaceDemoSeederService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:brickdefaultcheck;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "brick.calendar.google.encryption-secret=default-profile-test-key"
})
class DefaultProfileDevPortalBlockedTest {

    @Autowired private ApplicationContext applicationContext;
    @Autowired private WebApplicationContext webApplicationContext;

    @Test
    @DisplayName("AUDIT-001: Dev Portal beans and /api/dev/** endpoints are disabled under default profile")
    void devPortalDisabledUnderDefaultProfile() throws Exception {
        assertThat(applicationContext.getBeansOfType(DevPortalController.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(DevPortalService.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(WorkspaceDemoSeederService.class)).isEmpty();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        mockMvc.perform(get("/api/dev/tables"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/dev/seed-workspace"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/dev/seed-workspace").with(csrf()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/dev use/dev use.html"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/dev use/dev use.html").with(user("tester")))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/dev use/dev use.md").with(user("tester")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("AUDIT-004: TokenEncryptionService fails fast outside dev/local/test when encryption secret is blank")
    void tokenEncryptionServiceRequiresSecretOutsideDevLocalTest() {
        GoogleCalendarProperties props = new GoogleCalendarProperties();
        props.setEncryptionSecret("");
        MockEnvironment prodEnv = new MockEnvironment();

        assertThatThrownBy(() -> new TokenEncryptionService(props, prodEnv))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BRICK_TOKEN_ENCRYPTION_KEY");
    }

    @Test
    @DisplayName("Default/prod profile refuses to start when BRICK_TOKEN_ENCRYPTION_KEY is missing")
    void defaultProfileRefusesToStartWithoutEncryptionKey() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(BrickApplication.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.datasource.url=jdbc:h2:mem:brickfailfast;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--spring.datasource.driver-class-name=org.h2.Driver",
                        "--spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
                        "--spring.jpa.hibernate.ddl-auto=create-drop",
                        "--spring.flyway.enabled=false",
                        "--brick.calendar.google.encryption-secret="
                ))
                .hasRootCauseMessage("BRICK_TOKEN_ENCRYPTION_KEY must be configured outside local/dev/test profiles");
    }

    @Test
    @DisplayName("Session timeout defaults to 12h with HttpOnly, Secure (in default/prod), and SameSite=Lax cookies")
    void sessionTimeoutAndCookieSecurityConfigured() {
        Environment env = applicationContext.getEnvironment();
        assertThat(env.getProperty("server.servlet.session.timeout")).isEqualTo("12h");
        assertThat(env.getProperty("server.servlet.session.cookie.http-only", Boolean.class)).isTrue();
        assertThat(env.getProperty("server.servlet.session.cookie.secure", Boolean.class)).isTrue();
        assertThat(env.getProperty("server.servlet.session.cookie.same-site")).isEqualTo("lax");
    }
}
