package com.finpay.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finpay.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Per-account lockout through the real HTTP layer and the database (threshold lowered to 3). */
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "finpay.login-lockout.max-failures=3",
        "finpay.login-lockout.base-seconds=60"
})
class LoginLockoutApiTest extends AbstractPostgresIntegrationTest {

    private static final String PASSWORD = "Str0ng@Pass";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    private String register() throws Exception {
        String email = "lock-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Lock Tester", "email", email, "password", PASSWORD))))
                .andExpect(status().isOk());
        return email;
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))));
    }

    @Test
    void accountIsLockedAfterRepeatedWrongPasswordsEvenForTheCorrectPassword() throws Exception {
        String email = register();

        for (int i = 0; i < 3; i++) {
            login(email, "wrong-password").andExpect(status().isUnauthorized());
        }

        // Locked: refused before the password is checked, so the right one does not help either.
        login(email, PASSWORD)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void failuresBelowTheThresholdAndASuccessfulLoginDoNotLock() throws Exception {
        String email = register();

        login(email, "wrong-password").andExpect(status().isUnauthorized());
        login(email, "wrong-password").andExpect(status().isUnauthorized());
        login(email, PASSWORD).andExpect(status().isOk());

        // The success reset the counter: two more failures still do not lock.
        login(email, "wrong-password").andExpect(status().isUnauthorized());
        login(email, "wrong-password").andExpect(status().isUnauthorized());
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void lockoutOfOneAccountDoesNotAffectAnother() throws Exception {
        String victim = register();
        String other = register();

        for (int i = 0; i < 3; i++) {
            login(victim, "wrong-password").andExpect(status().isUnauthorized());
        }

        login(other, PASSWORD).andExpect(status().isOk());
    }
}
