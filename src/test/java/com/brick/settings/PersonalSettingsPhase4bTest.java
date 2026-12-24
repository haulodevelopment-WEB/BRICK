package com.brick.settings;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class PersonalSettingsPhase4bTest {

    @Autowired private WebApplicationContext context;

    private MockMvc buildMockMvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private MockHttpSession registerPersonal(MockMvc mockMvc, String prefix) throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        MvcResult res = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "PERSONAL",
                                  "account": {
                                    "fullName": "Settings User",
                                    "email": "%s-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": { "name": "Set WS %s", "timezone": "UTC" },
                                  "acceptTerms": true
                                }
                                """.formatted(prefix, s, s)))
                .andExpect(status().isCreated())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Rejects reviewNudgeDays outside 1..14")
    void rejectsInvalidReviewNudgeDays() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "ps-nudge");

        mockMvc.perform(put("/api/me/workspace-settings").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reviewNudgeDays\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/me/workspace-settings").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reviewNudgeDays\":15}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Rejects invalid dailyCheckinReminderTime not in HH:mm format")
    void rejectsInvalidReminderTime() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "ps-time");

        mockMvc.perform(put("/api/me/workspace-settings").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dailyCheckinReminderTime\":\"25:00\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/me/workspace-settings").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dailyCheckinReminderTime\":\"5pm\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Persists and returns dailyCheckinEnabled, reminderTime, reviewNudgeDays, and desktopNotifications")
    void persistsAllPhase4bSettings() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "ps-save");

        mockMvc.perform(put("/api/me/workspace-settings").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "dailyCheckinEnabled": true,
                                  "dailyCheckinReminderTime": "18:30",
                                  "reviewNudgeDays": 5,
                                  "desktopNotifications": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dailyCheckinEnabled").value(true))
                .andExpect(jsonPath("$.data.dailyCheckinReminderTime").value("18:30"))
                .andExpect(jsonPath("$.data.reviewNudgeDays").value(5))
                .andExpect(jsonPath("$.data.desktopNotifications").value(false));

        mockMvc.perform(get("/api/me/workspace-settings").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dailyCheckinEnabled").value(true))
                .andExpect(jsonPath("$.data.dailyCheckinReminderTime").value("18:30"))
                .andExpect(jsonPath("$.data.reviewNudgeDays").value(5))
                .andExpect(jsonPath("$.data.desktopNotifications").value(false));
    }
}
