package com.holidaybooking.backend.payment.api;

import com.holidaybooking.backend.payment.application.PaymentService;
import com.holidaybooking.backend.payment.domain.SandboxCallbackAuthenticator;
import com.holidaybooking.backend.shared.domain.DomainException;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/** Signed local sandbox callback; no browser session can authorize a payment through this route. */
@RestController
@ConditionalOnProperty(name = "booking.payment-mode", havingValue = "wiremock")
public class WireMockCallbackController {
    private static final int MAX_BODY_BYTES = 1024;
    private final SandboxCallbackAuthenticator signatures;
    private final PaymentService payments;
    private final ObjectMapper json;

    public WireMockCallbackController(
            SandboxCallbackAuthenticator signatures, PaymentService payments, ObjectMapper json) {
        this.signatures = signatures;
        this.payments = payments;
        this.json = json;
    }

    @PostMapping(
            value = "/api/v1/payment-callbacks/wiremock",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(
            @RequestHeader("X-Sandbox-Time") String timestamp,
            @RequestHeader("X-Sandbox-Signature") String signature,
            HttpServletRequest request)
            throws IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            throw DomainException.invalid("CALLBACK_CONTRACT", "Sandbox callback is too large");
        }
        if (!signatures.verify(timestamp, body, signature))
            throw new DomainException(
                    DomainException.Kind.FORBIDDEN,
                    "CALLBACK_SIGNATURE",
                    "Invalid sandbox signature");
        JsonNode payload;
        try {
            payload = json.readTree(body);
        } catch (JacksonException invalidJson) {
            throw DomainException.invalid("CALLBACK_CONTRACT", "Invalid sandbox callback JSON");
        }
        var trade = payload == null ? null : payload.get("outTradeNo");
        if (trade == null || !trade.isTextual() || !trade.asText().matches("[A-Za-z0-9_-]{1,80}"))
            throw DomainException.invalid("CALLBACK_CONTRACT", "Invalid sandbox trade number");
        payments.sandboxCallback(trade.asText());
    }
}
