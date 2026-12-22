package com.holidaybooking.backend.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static com.holidaybooking.backend.support.TestEvidence.actual;

import com.holidaybooking.backend.mail.domain.EmailSender;
import com.holidaybooking.backend.identity.domain.IdentityRepository;
import com.holidaybooking.backend.mail.infrastructure.ConfiguredEmailSender;
import com.holidaybooking.backend.shared.application.IntegrationCircuit;
import com.holidaybooking.backend.shared.config.BookingProperties;
import com.holidaybooking.backend.support.CaseSpec;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Real SMTP dialogue on loopback, using the production adapter and Jakarta Mail transport. */
@Tag("channels")
class SmtpTransportFailureTest {
    private static final EmailSender.Message MESSAGE =
            new EmailSender.Message(null, "guest@smtp-fixture.localhost", "Fixture", "Local only");

    private enum Scenario {
        ACCEPTED(EmailSender.Outcome.SENT, "DATA_END"),
        AUTHENTICATION_REJECTED(EmailSender.Outcome.FAILED, "AUTH"),
        RECIPIENT_TEMPORARILY_REJECTED(EmailSender.Outcome.RETRY, "RCPT"),
        RECIPIENT_PERMANENTLY_REJECTED(EmailSender.Outcome.FAILED, "RCPT"),
        DATA_TEMPORARILY_REJECTED(EmailSender.Outcome.RETRY, "DATA_END"),
        CONNECTION_LOST_AFTER_DATA(EmailSender.Outcome.UNKNOWN, "DATA_END");

        private final EmailSender.Outcome expected;
        private final String lastMessagePhase;

        Scenario(EmailSender.Outcome expected, String lastMessagePhase) {
            this.expected = expected;
            this.lastMessagePhase = lastMessagePhase;
        }
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(Scenario.class)
    @CaseSpec(input = "Scripted loopback SMTP response or disconnect for the named scenario",
            expected = "Adapter outcome matches the completed SMTP stage and rejection or acceptance")
    void classifiesRepliesFromTheActualSmtpTransport(Scenario scenario) throws Exception {
        try (var server = loopbackServer(); var executor = Executors.newSingleThreadExecutor()) {
            var dialogue = executor.submit(() -> exchange(server, scenario));
            var outcome = adapter(server.getLocalPort(), scenario == Scenario.AUTHENTICATION_REJECTED)
                    .sendMessage(MESSAGE);
            var phases = dialogue.get(8, TimeUnit.SECONDS);
            actual(Map.of("scenario", scenario.name(), "phases", phases, "outcome", outcome.outcome()));
            assertThat(phases).contains(scenario.lastMessagePhase);
            assertThat(outcome.outcome()).isEqualTo(scenario.expected);
        }
    }

    @Test
    @CaseSpec(input = "SMTP transport connects to a closed loopback port", expected = "RETRY")
    void aRefusedConnectionAllowsBoundedRetry() throws IOException {
        int unusedPort;
        try (var server = loopbackServer()) {
            unusedPort = server.getLocalPort();
        }
        assertThat(actual(adapter(unusedPort, false).sendMessage(MESSAGE).outcome()))
                .isEqualTo(EmailSender.Outcome.RETRY);
    }

    private static ServerSocket loopbackServer() throws IOException {
        var server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        server.setSoTimeout(4000);
        return server;
    }

    private static ConfiguredEmailSender adapter(int port, boolean requireAuth) {
        var settings = new BookingProperties();
        settings.setEmailMode("smtp");
        settings.setEmailFrom("sender@smtp-fixture.localhost");
        settings.setEmailAllowlist(List.of(MESSAGE.recipient()));

        var transport = new JavaMailSenderImpl();
        transport.setHost("127.0.0.1");
        transport.setPort(port);
        var properties = transport.getJavaMailProperties();
        properties.setProperty("mail.smtp.localhost", "fixture.localhost");
        // Message-ID generation can otherwise look up the host's DNS name before sending MAIL FROM.
        properties.setProperty("mail.from", "sender@smtp-fixture.localhost");
        properties.setProperty("mail.smtp.connectiontimeout", "1500");
        properties.setProperty("mail.smtp.timeout", "1500");
        properties.setProperty("mail.smtp.writetimeout", "1500");
        if (requireAuth) {
            properties.setProperty("mail.smtp.auth", "true");
            properties.setProperty("mail.smtp.auth.mechanisms", "PLAIN");
            transport.setUsername("local-fixture");
            transport.setPassword("local-fixture-password");
        }
        var circuit = new IntegrationCircuit(Clock.systemUTC(), new SimpleMeterRegistry());
        return new ConfiguredEmailSender(circuit, settings, transport, org.mockito.Mockito.mock(IdentityRepository.class));
    }

    private static List<String> exchange(ServerSocket server, Scenario scenario) throws IOException {
        List<String> phases = new ArrayList<>();
        try (var socket = server.accept();
                var input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                var output = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.US_ASCII))) {
            socket.setSoTimeout(8000);
            reply(output, "220 fixture.localhost SMTP");
            for (String line; (line = input.readLine()) != null; ) {
                String command = line.split(" ", 2)[0].toUpperCase(Locale.ROOT);
                phases.add(command);
                switch (command) {
                    case "EHLO", "HELO" -> reply(output, "250-fixture.localhost\r\n250 AUTH PLAIN");
                    case "AUTH" -> reply(output, "535 5.7.8 Test credentials rejected");
                    case "MAIL", "RSET", "NOOP" -> reply(output, "250 OK");
                    case "RCPT" -> reply(output, switch (scenario) {
                        case RECIPIENT_TEMPORARILY_REJECTED -> "450 4.2.0 Temporary fixture rejection";
                        case RECIPIENT_PERMANENTLY_REJECTED -> "550 5.1.1 Permanent fixture rejection";
                        default -> "250 OK";
                    });
                    case "DATA" -> {
                        reply(output, "354 Send message data");
                        while ((line = input.readLine()) != null && !line.equals(".")) {
                            // Discard message contents. Record only the SMTP stage.
                        }
                        if (line == null) throw new IOException("Client closed before completing DATA");
                        phases.add("DATA_END");
                        if (scenario == Scenario.CONNECTION_LOST_AFTER_DATA) return phases;
                        reply(output, scenario == Scenario.DATA_TEMPORARILY_REJECTED
                                ? "451 4.3.0 Temporary failure after DATA" : "250 Message accepted");
                    }
                    case "QUIT" -> {
                        reply(output, "221 Bye");
                        return phases;
                    }
                    default -> reply(output, "500 Unexpected test command");
                }
            }
        } catch (SocketTimeoutException error) {
            throw new IOException("SMTP fixture timed out after stages " + phases, error);
        }
        return phases;
    }

    private static void reply(BufferedWriter output, String response) throws IOException {
        output.write(response + "\r\n");
        output.flush();
    }
}
