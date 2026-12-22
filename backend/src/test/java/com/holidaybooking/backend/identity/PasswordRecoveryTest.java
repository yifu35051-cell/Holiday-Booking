package com.holidaybooking.backend.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.holidaybooking.backend.identity.application.IdentityService;
import com.holidaybooking.backend.mail.domain.EmailSender;
import com.holidaybooking.backend.shared.config.BookingProperties;
import com.holidaybooking.backend.support.MySqlTestSupport;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class PasswordRecoveryTest extends MySqlTestSupport {
    @Autowired MockMvc mvc;
    @Autowired IdentityService identity;
    @Autowired ObjectMapper json;
    @Autowired BookingProperties settings;
    @MockitoBean EmailSender sender;

    private ResultActions submit(String path, Map<String, String> values) throws Exception {
        return mvc.perform(
                post("/api/v1/auth/" + path)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(values)));
    }

    @Test
    void resetRevokesSessionsAndRejectsWrongCodeReplayAndOldPassword() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        String password = UUID.randomUUID().toString();
        String updated = UUID.randomUUID().toString();
        identity.register(email, password, "Reset test");
        Cookie session =
                submit("login", Map.of("email", email, "password", password))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getCookie("SESSION");
        assertThat(session).isNotNull();
        mvc.perform(get("/api/v1/auth/me").cookie(session)).andExpect(status().isOk());
        String mode = settings.getEmailMode();
        try {
            settings.setEmailMode("smtp");
            when(sender.sendMessage(any()))
                    .thenReturn(new EmailSender.Result(EmailSender.Outcome.SENT, "accepted"));
            submit("password-reset/request", Map.of("email", "missing-" + email))
                    .andExpect(status().isNoContent());
            submit("password-reset/request", Map.of("email", email))
                    .andExpect(status().isNoContent());
            var message = ArgumentCaptor.forClass(EmailSender.Message.class);
            verify(sender, timeout(5000).times(1)).sendMessage(message.capture());
            assertThat(message.getValue().recipient()).isEqualTo(email);
            var digits = Pattern.compile("[0-9]{8}").matcher(message.getValue().body());
            assertThat(digits.find()).isTrue();
            String code = digits.group();
            String wrong = code.equals("00000000") ? "11111111" : "00000000";
            submit(
                            "password-reset/confirm",
                            Map.of("email", email, "code", wrong, "password", updated))
                    .andExpect(status().isUnprocessableEntity());
            var reset = Map.of("email", email, "code", code, "password", updated);
            submit("password-reset/confirm", reset).andExpect(status().isNoContent());
            mvc.perform(get("/api/v1/auth/me").cookie(session))
                    .andExpect(status().isUnauthorized());
            submit("password-reset/confirm", reset).andExpect(status().isUnprocessableEntity());
            submit("login", Map.of("email", email, "password", password))
                    .andExpect(status().isUnauthorized());
            submit("login", Map.of("email", email, "password", updated)).andExpect(status().isOk());
        } finally {
            settings.setEmailMode(mode);
        }
    }
}
