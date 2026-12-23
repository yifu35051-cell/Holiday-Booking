package com.holidaybooking.backend.identity.application;

import com.holidaybooking.backend.identity.domain.IdentityRepository;
import com.holidaybooking.backend.identity.domain.UserAccount;
import com.holidaybooking.backend.identity.domain.RecoveryRepository;
import com.holidaybooking.backend.mail.domain.EmailSender;
import com.holidaybooking.backend.shared.config.BookingProperties;
import com.holidaybooking.backend.shared.domain.DomainException;
import com.holidaybooking.backend.shared.domain.OperationStore;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.LocalDate;
import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
@Slf4j
public class PasswordRecovery {
    private final IdentityRepository users;
    private final RecoveryRepository store;
    private final RecoveryCodes codes;
    private final PasswordEncoder encoder;
    private final BookingProperties settings;
    private final EmailSender mail;
    private final OperationStore audit;
    private final TransactionTemplate tx;
    private final Clock clock;

    // Keep lookup and SMTP off the request thread. Bound queued work during SMTP outages.
    private final ThreadPoolExecutor delivery =
            new ThreadPoolExecutor(
                    1,
                    1,
                    30,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(32),
                    Thread.ofPlatform().daemon().name("password-recovery-", 0).factory());

    @PreDestroy
    void stop() {
        delivery.shutdownNow();
        delivery.getQueue().clear();
    }

    public void request(String input) {
        if (!"smtp".equals(settings.getEmailMode())) {
            throw DomainException.unavailable("此环境未开启邮件找回，请联系酒店管理员。");
        }
        String email = UserAccount.normalize(input);
        try {
            delivery.execute(
                    () -> {
                        try {
                            sendCode(email);
                        } catch (RuntimeException failure) {
                            // Exceptions from the mail adapter may contain the message body.
                            log.warn(
                                    "Password recovery delivery failed ({})",
                                    failure.getClass().getSimpleName());
                        }
                    });
        } catch (RejectedExecutionException full) {
            throw DomainException.unavailable("邮件服务繁忙，请稍后重试。");
        }
    }

    private void sendCode(String email) {
        if (!settings.isEmailAllowRegistered()
                && !settings.getEmailAllowlist().isEmpty()
                && settings.getEmailAllowlist().stream().noneMatch(email::equalsIgnoreCase)) return;
        var account = tx.execute(status -> users.byEmail(email).orElse(null));
        if (account == null || !account.isEnabled() || !account.getEmail().equals(email)) return;

        String code = codes.issue(email, account.getId(), account.getVersion());
        if (code == null) return;
        boolean accepted = false;
        try {
            var today = LocalDate.now(clock.withZone(settings.getZone()));
            if (!store.reserveEmail(today, settings.getEmailDailyLimit())) return;
            var result =
                    mail.sendMessage(
                            new EmailSender.Message(
                                    settings.getEmailFrom(),
                                    email,
                                    "Holiday Booking · 重置登录密码",
                                    "您好，您的登录密码重置验证码为 "
                                            + code
                                            + "，10 分钟内有效。请勿将验证码告诉任何人。\n\n"
                                            + "此操作不会修改支付 PIN。如非本人申请，请忽略此邮件。"));
            accepted =
                    result.outcome() == EmailSender.Outcome.SENT
                            || result.outcome() == EmailSender.Outcome.UNKNOWN;
            if (!accepted) log.warn("Password recovery mail not accepted ({})", result.outcome());
        } finally {
            if (!accepted) codes.invalidate(email);
        }
    }

    @Transactional
    public void confirm(String input, String code, String password) {
        IdentityService.validatePassword(password);
        String email = UserAccount.normalize(input);
        var owner = codes.consume(email, code);
        var user = users.lock(owner.id());
        if (!user.isEnabled()
                || !user.getEmail().equals(email)
                || user.getVersion() != owner.version()) {
            throw RecoveryCodes.invalid();
        }
        user.replacePasswordHash(encoder.encode(password));
        store.revokeSessions(user.getId());
        audit.audit(
                user.getId(),
                "PASSWORD_RESET",
                "USER",
                user.getId(),
                "Email code verified",
                clock.instant());
    }
}
