package com.holidaybooking.backend.identity.api;

import com.holidaybooking.backend.identity.application.PasswordRecovery;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth/password-reset")
@RequiredArgsConstructor
public class PasswordResetController {
    private final PasswordRecovery recovery;

    public record Request(@NotBlank @Email @Size(max = 254) String email) {}

    public record Confirmation(
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull @Pattern(regexp = "[0-9]{8}") String code,
            @NotBlank @Size(min = 12, max = 72) String password) {}

    /** Do not disclose account existence or SMTP delivery status. */
    @PostMapping("/request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void request(@Valid @RequestBody Request request) {
        recovery.request(request.email());
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@Valid @RequestBody Confirmation request) {
        recovery.confirm(request.email(), request.code(), request.password());
    }
}
