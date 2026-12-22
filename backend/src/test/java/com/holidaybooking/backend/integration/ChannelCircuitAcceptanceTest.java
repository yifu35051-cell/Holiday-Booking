package com.holidaybooking.backend.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.holidaybooking.backend.mail.domain.EmailSender;
import com.holidaybooking.backend.identity.domain.IdentityRepository;
import com.holidaybooking.backend.mail.infrastructure.ConfiguredEmailSender;
import com.holidaybooking.backend.payment.domain.PaymentGateway;
import com.holidaybooking.backend.payment.infrastructure.PersistentSandboxGateway;
import com.holidaybooking.backend.payment.infrastructure.WireMockPaymentGateway;
import com.holidaybooking.backend.shared.application.IntegrationCircuit;
import com.holidaybooking.backend.shared.config.BookingProperties;
import com.holidaybooking.backend.shared.domain.DomainException;
import com.holidaybooking.backend.support.CaseSpec;
import com.holidaybooking.backend.support.TestEvidence;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import tools.jackson.databind.ObjectMapper;

class ChannelCircuitAcceptanceTest {
    @Test
    @CaseSpec(input = "Five HTTP 503s, then calls while OPEN and a concurrent recovery probe",
            expected = "HTTP counts 5 while OPEN, 6 while HALF_OPEN, 7 after recovery; only the two valid replies reach the ledger")
    void paymentCircuitStopsOutboundHttpUntilOneProbeRecovers() throws Exception {
        var clock = mock(Clock.class);
        var now = new AtomicLong();
        when(clock.millis()).thenAnswer(invocation -> now.get());
        var calls = new AtomicInteger();
        var probeEntered = new CountDownLatch(1);
        var finishProbe = new CountDownLatch(1);
        var ledger = mock(PersistentSandboxGateway.class);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/channel/create", exchange -> {
            int call = calls.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            if (call == 6) {
                probeEntered.countDown();
                await(finishProbe);
            }
            byte[] body = "{\"operation\":\"create\",\"outTradeNo\":\"HB-CIRCUIT\",\"decision\":\"ACCEPTED\"}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(call <= 5 ? 503 : 200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        try (var tasks = Executors.newVirtualThreadPerTaskExecutor()) {
            server.setExecutor(tasks);
            server.start();
            var gateway = new WireMockPaymentGateway(ledger, new ObjectMapper(),
                    "http://127.0.0.1:" + server.getAddress().getPort(), guard(clock));
            var command = new PaymentGateway.Command("HB-CIRCUIT", "Alipay", new BigDecimal("100.00"),
                    Instant.parse("2026-12-01T00:00:00Z"), "fixture");
            try {
                for (int index = 0; index < 5; index++) expectChannelFailure(gateway, command);
                now.set(29999);
                expectChannelFailure(gateway, command);
                assertThat(calls.get()).isEqualTo(5);
                now.set(30000);
                var probe = tasks.submit(() -> gateway.create(command));
                await(probeEntered);
                expectChannelFailure(gateway, command);
                assertThat(calls.get()).isEqualTo(6);
                verifyNoInteractions(ledger);
                finishProbe.countDown();
                probe.get(4, TimeUnit.SECONDS);
                gateway.create(command);
                verify(ledger, times(2)).create(command);
                assertThat(TestEvidence.actual(calls.get())).isEqualTo(7);
            } finally {
                finishProbe.countDown();
                server.stop(0);
            }
        }
    }

    @Test
    @CaseSpec(input = "Five SMTP connection failures and overlapping calls at recovery",
            expected = "Zero transport calls while OPEN, one probe while HALF_OPEN, and restored sending on success")
    void mailCircuitStopsTransportUntilOneProbeRecovers() throws Exception {
        var clock = mock(Clock.class);
        var now = new AtomicLong();
        when(clock.millis()).thenAnswer(invocation -> now.get());
        var calls = new AtomicInteger();
        var entered = new CountDownLatch(1);
        var finish = new CountDownLatch(1);
        var transport = mock(JavaMailSender.class);
        doAnswer(invocation -> {
            int call = calls.incrementAndGet();
            if (call <= 5) throw new MailSendException("fixture", new ConnectException("fixture"));
            if (call == 6) await(finish, entered);
            return null;
        }).when(transport).send(any(SimpleMailMessage.class));
        var settings = new BookingProperties();
        settings.setEmailMode("smtp");
        settings.setEmailFrom("sender@smtp-fixture.localhost");
        var sender = new ConfiguredEmailSender(guard(clock), settings, transport, org.mockito.Mockito.mock(IdentityRepository.class));
        var message = new EmailSender.Message(null, "guest@smtp-fixture.localhost", "fixture", "body");
        for (int index = 0; index < 5; index++) assertThat(sender.sendMessage(message).outcome()).isEqualTo(EmailSender.Outcome.RETRY);
        now.set(29999);
        assertThat(sender.sendMessage(message).outcome()).isEqualTo(EmailSender.Outcome.RETRY);
        assertThat(calls.get()).isEqualTo(5);
        now.set(30000);
        try (var tasks = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                var probe = tasks.submit(() -> sender.sendMessage(message));
                await(entered);
                assertThat(sender.sendMessage(message).outcome()).isEqualTo(EmailSender.Outcome.RETRY);
                assertThat(calls.get()).isEqualTo(6);
                finish.countDown();
                assertThat(probe.get(4, TimeUnit.SECONDS).outcome()).isEqualTo(EmailSender.Outcome.SENT);
                assertThat(sender.sendMessage(message).outcome()).isEqualTo(EmailSender.Outcome.SENT);
                assertThat(TestEvidence.actual(calls.get())).isEqualTo(7);
            } finally { finish.countDown(); }
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(3, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(error);
        }
    }

    private static void await(CountDownLatch finish, CountDownLatch entered) {
        entered.countDown();
        await(finish);
    }

    private static IntegrationCircuit guard(Clock clock) {
        return new IntegrationCircuit(clock, new SimpleMeterRegistry());
    }

    private static void expectChannelFailure(WireMockPaymentGateway gateway, PaymentGateway.Command command) {
        assertThatThrownBy(() -> gateway.create(command)).isInstanceOf(DomainException.class);
    }
}
