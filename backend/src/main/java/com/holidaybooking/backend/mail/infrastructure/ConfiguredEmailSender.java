package com.holidaybooking.backend.mail.infrastructure;

import com.holidaybooking.backend.identity.domain.IdentityRepository;
import com.holidaybooking.backend.identity.domain.UserAccount;
import com.holidaybooking.backend.mail.domain.EmailSender;
import com.holidaybooking.backend.shared.config.BookingProperties;

import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.smtp.SMTPSenderFailedException;
import org.springframework.dao.DataAccessException;
import org.springframework.mail.*;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;

/** 可配置邮件适配器：本地只记录模拟结果，SMTP 模式才发出实际邮件。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ConfiguredEmailSender implements EmailSender {
    private final com.holidaybooking.backend.shared.application.IntegrationCircuit circuit;
    private final BookingProperties settings;
    private final org.springframework.mail.javamail.JavaMailSender sender;

    private final IdentityRepository accounts;

    // Check at dispatch time so new accounts need no configuration change or restart.
    // Exact matching also guards against broader database collation rules.
    private boolean canDeliver(String recipient) {
        if (settings.isEmailAllowRegistered()) {
            var account = accounts.byEmail(recipient);
            if (account.isPresent()) {
                var user = account.get();
                return user.isEnabled() && user.getEmail().equals(recipient);
            }
        }
        return settings.getEmailAllowlist().stream().anyMatch(recipient::equalsIgnoreCase)
                || (!settings.isEmailAllowRegistered() && settings.getEmailAllowlist().isEmpty());
    }

    public Result sendMessage(Message mail) {
        if ("log".equals(settings.getEmailMode())) {
            log.info("Simulated email; no SMTP transmission");
            return new Result(Outcome.SIMULATED, "Local simulation; no email delivered");
        }
        if (!"smtp".equals(settings.getEmailMode())) {
            return new Result(Outcome.FAILED, "Email transport disabled");
        }
        if (settings.getEmailFrom().isBlank()) {
            return new Result(Outcome.FAILED, "MAIL_FROM is required");
        }
        if (settings.isEmailAllowlistRequired() && settings.getEmailAllowlist().isEmpty()) {
            return new Result(
                    Outcome.FAILED,
                    "MAIL_RECIPIENT_ALLOWLIST must be configured before external SMTP delivery");
        }
        String recipient = UserAccount.normalize(mail.recipient());
        if (recipient.endsWith(".test")
                || recipient.endsWith(".invalid")
                || recipient.endsWith("@example.com")
                || recipient.endsWith("@example.net")
                || recipient.endsWith("@example.org")) {
            return new Result(
                    Outcome.FAILED, "Reserved fixture address: no external SMTP transmission");
        }
        try {
            if (!canDeliver(recipient)) {
                return new Result(Outcome.FAILED, "Recipient is outside the delivery allowlist");
            }
        } catch (DataAccessException | jakarta.persistence.PersistenceException failure) {
            // No SMTP call has occurred. Leave the task eligible for bounded retries.
            log.warn("Recipient lookup failed before SMTP ({})", failure.getClass().getSimpleName());
            return new Result(Outcome.RETRY, "Recipient lookup unavailable before SMTP");
        }
        var message = new SimpleMailMessage();
        message.setFrom(settings.getEmailFrom());
        message.setTo(recipient);
        message.setReplyTo(mail.replyTo());
        message.setSubject(mail.subject());
        message.setText(mail.body());
        var permit = circuit.tryAcquire("smtp");
        if (permit == null) return new Result(Outcome.RETRY, "SMTP circuit open; retry later");
        long started = System.nanoTime();
        boolean healthy = false;
        try {
            if (HotelCorrespondence.hasLink(settings, mail)) {
                HotelCorrespondence.send(sender, settings, mail);
            } else {
                sender.send(message);
            }
            healthy = true;
            return new Result(Outcome.SENT, "SMTP accepted; delivery is not guaranteed");
        } catch (MailAuthenticationException | MailPreparationException ex) {
            return new Result(
                    Outcome.FAILED,
                    "SMTP credentials or message preparation rejected; fix configuration before"
                        + " retry");
        } catch (MailException ex) {
            Result result = classifyFailure(ex);
            // An explicit permanent envelope rejection still proves the SMTP server responded.
            healthy = result.outcome() == Outcome.FAILED;
            return result;
        } finally {
            circuit.complete(permit, healthy);
            circuit.duration("smtp", System.nanoTime() - started);
        }
    }

    private static Result classifyFailure(MailException failure) {
        var pending = new ArrayDeque<Throwable>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        pending.add(failure);
        Integer rejection = null;
        boolean connectionFailed = false;
        while (!pending.isEmpty() && seen.size() < 24) {
            Throwable error = pending.removeFirst();
            if (!seen.add(error)) continue;
            if (error instanceof SendFailedException send
                    && send.getValidSentAddresses() != null
                    && send.getValidSentAddresses().length > 0) {
                return uncertain();
            }
            Integer reply = smtpRejection(error);
            if (reply != null && (rejection == null || reply >= 500)) rejection = reply;
            if (error instanceof java.net.ConnectException
                    || error instanceof java.net.UnknownHostException) {
                connectionFailed = true;
            }
            if (error.getCause() != null) pending.add(error.getCause());
            if (error instanceof MessagingException message && message.getNextException() != null) {
                pending.add(message.getNextException());
            }
            if (error instanceof MailSendException send) {
                Collections.addAll(pending, send.getMessageExceptions());
            }
        }
        if (rejection != null) {
            return rejection >= 500
                    ? new Result(
                            Outcome.FAILED, "SMTP permanently rejected message (" + rejection + ")")
                    : new Result(
                            Outcome.RETRY, "SMTP temporarily rejected message (" + rejection + ")");
        }
        return connectionFailed
                ? new Result(
                        Outcome.RETRY, "SMTP connection not established; bounded retry scheduled")
                : uncertain();
    }

    private static Integer smtpRejection(Throwable error) {
        String command;
        int code;
        if (error instanceof SMTPSendFailedException send) {
            command = send.getCommand();
            code = send.getReturnCode();
        } else if (error instanceof SMTPAddressFailedException address) {
            command = address.getCommand();
            code = address.getReturnCode();
        } else if (error instanceof SMTPSenderFailedException senderFailure) {
            command = senderFailure.getCommand();
            code = senderFailure.getReturnCode();
        } else {
            return null;
        }
        if (command == null || code < 400 || code >= 600) return null;
        String phase = command.toUpperCase(Locale.ROOT);
        // QUIT can fail after acceptance. Only a negative reply during the message transaction
        // proves that the sole recipient's submission did not complete.
        return phase.equals(".")
                        || phase.equals("DATA")
                        || phase.startsWith("RCPT TO:")
                        || phase.startsWith("MAIL FROM:")
                ? code
                : null;
    }

    private static Result uncertain() {
        return new Result(Outcome.UNKNOWN, "SMTP outcome is uncertain; review before retrying");
    }
}
