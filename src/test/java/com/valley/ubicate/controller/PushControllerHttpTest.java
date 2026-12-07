package com.valley.ubicate.controller;

import com.valley.ubicate.push.PushController;
import com.valley.ubicate.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PushControllerHttpTest {
    private JdbcTemplate jdbc;
    private MockMvc mvc;
    private static final String PATH = "/api/dispositivos-push/00000000-0000-0000-0000-000000000001";
    @BeforeEach void setup() {
        jdbc = mock(JdbcTemplate.class);
        mvc = MockMvcBuilders.standaloneSetup(new PushController(jdbc, mock(JwtService.class))).build();
    }
    @Test void disabledPushReturns503WithoutWriting() throws Exception {
        mvc.perform(put(PATH).principal(() -> "user@example.com").header("Authorization", "Bearer test")
            .contentType("application/json").content("{\"token\":\"fcm-token\"}"))
            .andExpect(status().isServiceUnavailable());
        verifyNoInteractions(jdbc);
    }
    @Test void blankTokenIsRejected() throws Exception {
        mvc.perform(put(PATH).principal(() -> "user@example.com").header("Authorization", "Bearer test")
            .contentType("application/json").content("{\"token\":\" \"}"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(jdbc);
    }
    @Test void invalidInstallationIsRejected() throws Exception {
        mvc.perform(put("/api/dispositivos-push/not-a-uuid").principal(() -> "user@example.com")
            .header("Authorization", "Bearer test").contentType("application/json").content("{\"token\":\"fcm\"}"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(jdbc);
    }
}
