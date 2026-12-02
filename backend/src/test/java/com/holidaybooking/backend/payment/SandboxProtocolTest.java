package com.holidaybooking.backend.payment;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.holidaybooking.backend.payment.api.WireMockCallbackController;
import com.holidaybooking.backend.payment.application.PaymentService;
import com.holidaybooking.backend.payment.application.SandboxPinHasher;
import com.holidaybooking.backend.payment.domain.PaymentGateway;
import com.holidaybooking.backend.payment.infrastructure.*;
import com.holidaybooking.backend.shared.application.IntegrationCircuit;
import com.holidaybooking.backend.shared.domain.DomainException;
import com.holidaybooking.backend.support.CaseSpec;
import com.holidaybooking.backend.support.TestEvidence;
import com.sun.net.httpserver.HttpServer;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** No Docker, database or SMTP. Contract tests exercise actual HTTP and fail-closed behavior. */
@Tag("channels")
class SandboxProtocolTest {
    private static final Instant NOW = Instant.parse("2026-11-07T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String CALLBACK_KEY = "12345678901234567890123456789012";
    private static final String TIMESTAMP = Long.toString(NOW.getEpochSecond());

    @Test
    @CaseSpec(
            input =
                    "HMAC secret=32 ASCII characters; timestamp=T0; trade=HB123; tampered"
                        + " body/signature and timestamp T0-301s",
            expected =
                    "Original signature accepted; altered body, malformed signature and stale event"
                        + " rejected")
    void callbackRejectsTamperingAndStaleEvents() {
        var signer = new SandboxEventSignature(CALLBACK_KEY, "", CLOCK);
        byte[] body = jsonBytes("{\"outTradeNo\":\"HB123\"}");
        String signature = signer.sign(TIMESTAMP, body);
        assertThat(TestEvidence.actual(signer.verify(TIMESTAMP, body, signature))).isTrue();
        byte[] altered = jsonBytes("{\"outTradeNo\":\"HB123\"} ");
        assertThat(signer.verify(TIMESTAMP, altered, signature)).isFalse();
        assertThat(signer.verify(TIMESTAMP, body, "not-hex")).isFalse();
        String stale = Long.toString(NOW.minusSeconds(301).getEpochSecond());
        assertThat(signer.verify(stale, body, signer.sign(stale, body))).isFalse();
        String future = Long.toString(NOW.plusSeconds(301).getEpochSecond());
        assertThat(signer.verify(future, body, signer.sign(future, body))).isFalse();
        String replacement = "ab".repeat(32);
        var rotating = new SandboxEventSignature(replacement, CALLBACK_KEY, CLOCK);
        assertThat(rotating.verify(TIMESTAMP, body, signature)).isTrue();
        assertThat(signer.verify(TIMESTAMP, body, rotating.sign(TIMESTAMP, body))).isFalse();
        assertThat(
                        new SandboxEventSignature(replacement, "", CLOCK)
                                .verify(TIMESTAMP, body, signature))
                .isFalse();
    }

    @Test
    @CaseSpec(
            input =
                    "Five consecutive channel failures at t=0; retry at t=29999ms and t=30000ms;"
                        + " one probe succeeds",
            expected =
                    "Circuit rejects calls before 30s, admits one half-open probe, rejects"
                        + " concurrent probe, closes on success")
    void circuitAllowsOnlyOneRecoveryProbe() {
        var clock = mock(Clock.class);
        when(clock.millis()).thenReturn(0L);
        var guard = new IntegrationCircuit(clock, new SimpleMeterRegistry());
        var late = guard.tryAcquire("channel");
        for (int i = 0; i < 5; i++) {
            var permit = guard.tryAcquire("channel");
            assertThat(permit).isNotNull();
            guard.complete(permit, false);
        }
        when(clock.millis()).thenReturn(29999L);
        assertThat(guard.tryAcquire("channel")).isNull();
        when(clock.millis()).thenReturn(30000L);
        var probe = guard.tryAcquire("channel");
        assertThat(probe).isNotNull();
        guard.complete(late, true);
        assertThat(guard.tryAcquire("channel")).isNull();
        guard.complete(probe, true);
        assertThat(TestEvidence.actual(guard.tryAcquire("channel") != null)).isTrue();
    }

    @Test
    @CaseSpec(
            input =
                    "POST /channel/create for HB123; HTTP 503, mismatched HB999, oversized and"
                        + " stalled bodies",
            expected =
                    "All invalid responses rejected; a valid matching response reaches the ledger"
                        + " once")
    void httpFailuresAndMismatchedTradesCannotReachLedger() throws Exception {
        var ledger = mock(PersistentSandboxGateway.class);
        var mode = new AtomicInteger(503);
        var stall = new java.util.concurrent.atomic.AtomicBoolean();
        var response =
                new AtomicReference<>(
                        jsonBytes(
                                "{\"operation\":\"create\",\"outTradeNo\":\"HB999\",\"decision\":\"ACCEPTED\"}"));
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/channel/create",
                exchange -> {
                    exchange.getRequestBody().readAllBytes();
                    byte[] body = response.get();
                    exchange.sendResponseHeaders(mode.get(), body.length);
                    try (var output = exchange.getResponseBody()) {
                        if (stall.get()) {
                            output.write(body, 0, 1);
                            output.flush();
                            try {
                                Thread.sleep(5_000);
                            } catch (InterruptedException interrupted) {
                                Thread.currentThread().interrupt();
                                return;
                            }
                            output.write(body, 1, body.length - 1);
                            return;
                        }
                        output.write(body);
                    }
                });
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            server.setExecutor(executor);
            server.start();
            try {
                var gateway =
                        new WireMockPaymentGateway(
                                ledger,
                                new ObjectMapper(),
                                "http://127.0.0.1:" + server.getAddress().getPort(),
                                new IntegrationCircuit(CLOCK, new SimpleMeterRegistry()));
                var command =
                        new PaymentGateway.Command(
                                "HB123",
                                "Alipay",
                                new BigDecimal("100.00"),
                                NOW.plusSeconds(900),
                                "stay");
                assertThatThrownBy(() -> gateway.create(command))
                        .isInstanceOf(DomainException.class);
                mode.set(200);
                assertThatThrownBy(() -> gateway.create(command))
                        .isInstanceOf(DomainException.class);
                response.set(new byte[4097]);
                assertThatThrownBy(() -> gateway.create(command))
                        .isInstanceOf(DomainException.class);
                response.set(
                        jsonBytes(
                                "{\"operation\":\"create\",\"outTradeNo\":\"HB123\",\"decision\":\"ACCEPTED\"}"));
                stall.set(true);
                assertThatThrownBy(() -> gateway.create(command))
                        .isInstanceOf(DomainException.class);
                stall.set(false);
                verifyNoInteractions(ledger);
                gateway.create(command);
                verify(ledger).create(command);
                TestEvidence.actual(
                        "503, mismatched, oversized and stalled responses blocked; matching"
                            + " response delegated once");
            } finally {
                server.stop(0);
            }
        }
    }

    @Test
    @CaseSpec(
            input = "Signed UTF-8 JSON, altered bytes, signed non-string trade and 1025-byte body",
            expected = "Only valid signed JSON with a string trade invokes payment reconciliation")
    void callbackBoundsBodyAndAuthenticatesBeforeParsing() throws Exception {
        var signer = new SandboxEventSignature(CALLBACK_KEY, "", CLOCK);
        var payments = mock(PaymentService.class);
        var controller = new WireMockCallbackController(signer, payments, new ObjectMapper());
        byte[] valid = jsonBytes("{\"outTradeNo\":\"HB123\",\"note\":\"确认\"}");
        byte[] altered = jsonBytes("{\"outTradeNo\":\"HB123\",\"note\":\"篡改\"}");
        assertThatThrownBy(
                        () ->
                                controller.receive(
                                        TIMESTAMP, signer.sign(TIMESTAMP, valid), request(altered)))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        failure -> assertThat(failure.getCode()).isEqualTo("CALLBACK_SIGNATURE"));
        for (byte[] invalid :
                new byte[][] {jsonBytes("{\"outTradeNo\":123}"), jsonBytes("{"), new byte[1025]}) {
            assertThatThrownBy(
                            () ->
                                    controller.receive(
                                            TIMESTAMP,
                                            signer.sign(TIMESTAMP, invalid),
                                            request(invalid)))
                    .isInstanceOfSatisfying(
                            DomainException.class,
                            failure ->
                                    assertThat(failure.getCode()).isEqualTo("CALLBACK_CONTRACT"));
        }
        verifyNoInteractions(payments);
        controller.receive(TIMESTAMP, signer.sign(TIMESTAMP, valid), request(valid));
        verify(payments).sandboxCallback("HB123");
        TestEvidence.actual("Only the exact signed UTF-8 callback reached reconciliation");
    }

    @Test
    @CaseSpec(
            input = "Legacy BCrypt PIN, independent 32-byte pepper, correct and wrong PIN/user/key",
            expected =
                    "Legacy PIN can be upgraded; protected hash requires correct PIN, account and"
                        + " key")
    void walletPinProtectionPreservesLegacyAndBindsAccount() {
        var bcrypt = new BCryptPasswordEncoder(4);
        var legacy = new SandboxPinHasher(bcrypt, "", "");
        String key = "01".repeat(32);
        String replacement = "02".repeat(32);
        var protectedPins = new SandboxPinHasher(bcrypt, key, "");
        var rotating = new SandboxPinHasher(bcrypt, replacement, key);
        String previous = legacy.encode(7, "123456");
        assertThat(protectedPins.matches(7, "123456", previous)).isTrue();
        assertThat(protectedPins.needsUpgrade(previous)).isTrue();

        String protectedValue = protectedPins.encode(7, "123456");
        assertThat(protectedValue).startsWith("p1:").hasSizeLessThanOrEqualTo(100);
        assertThat(protectedPins.needsUpgrade(protectedValue)).isFalse();
        assertThat(protectedPins.matches(7, "123456", protectedValue)).isTrue();
        assertThat(protectedPins.matches(7, "123457", protectedValue)).isFalse();
        assertThat(protectedPins.matches(8, "123456", protectedValue)).isFalse();
        assertThat(rotating.matches(7, "123456", protectedValue)).isTrue();
        assertThat(rotating.needsUpgrade(protectedValue)).isTrue();
        String rotated = rotating.encode(7, "123456");
        var activeOnly = new SandboxPinHasher(bcrypt, replacement, "");
        assertThat(activeOnly.matches(7, "123456", rotated)).isTrue();
        for (var hasher : java.util.List.of(legacy, activeOnly)) {
            assertThatThrownBy(() -> hasher.matches(7, "123456", protectedValue))
                    .isInstanceOfSatisfying(
                            DomainException.class,
                            failure ->
                                    assertThat(failure.getKind())
                                            .isEqualTo(DomainException.Kind.UNAVAILABLE));
        }
        TestEvidence.actual(
                "Legacy PIN accepted; protected PIN bound to account and independent key");
    }

    private static MockHttpServletRequest request(byte[] bytes) {
        var request = new MockHttpServletRequest();
        request.setContent(bytes);
        return request;
    }

    private static byte[] jsonBytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
