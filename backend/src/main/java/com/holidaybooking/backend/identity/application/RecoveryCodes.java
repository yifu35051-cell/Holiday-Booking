package com.holidaybooking.backend.identity.application;

import com.holidaybooking.backend.shared.domain.DomainException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Single ECS instance. Only keyed digests are retained. A restart invalidates all codes. */
@Component
@RequiredArgsConstructor
class RecoveryCodes {
    record Owner(long id, long version) {}

    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key = new SecretKeySpec(random.generateSeed(32), "HmacSHA256");
    private final Map<String, Challenge> challenges = new HashMap<>();

    private static final class Challenge {
        Instant windowStart;
        Instant sent;
        int issued;
        int attempts;
        Owner owner;
        byte[] digest;
    }

    synchronized String issue(String email, long id, long version) {
        Instant now = clock.instant();
        challenges.values().removeIf(c -> !now.isBefore(c.sent.plusSeconds(3600)));
        Challenge c = challenges.computeIfAbsent(email, unused -> new Challenge());
        if (c.sent != null && now.isBefore(c.sent.plusSeconds(60))) return null;
        if (c.windowStart == null || !now.isBefore(c.windowStart.plusSeconds(3600))) {
            c.windowStart = now;
            c.issued = 0;
        }
        if (c.issued >= 5) return null;
        String code = String.format(Locale.ROOT, "%08d", random.nextInt(100_000_000));
        c.issued++;
        c.sent = now;
        c.owner = new Owner(id, version);
        c.attempts = 0;
        c.digest = digest(email, code);
        return code;
    }

    synchronized Owner consume(String email, String code) {
        Challenge c = challenges.get(email);
        if (c == null || c.digest == null || !clock.instant().isBefore(c.sent.plusSeconds(600))) {
            throw invalid();
        }
        if (!MessageDigest.isEqual(c.digest, digest(email, code))) {
            if (++c.attempts >= 5) c.digest = null;
            throw invalid();
        }
        c.digest = null;
        return c.owner;
    }

    synchronized void invalidate(String email) {
        var c = challenges.get(email);
        if (c != null) c.digest = null;
    }

    static DomainException invalid() {
        return DomainException.invalid("INVALID_RESET_CODE", "验证码错误、已过期或尝试次数过多，请核对最新邮件或重新获取。");
    }

    private byte[] digest(String email, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal((email + ":" + code).getBytes(StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
