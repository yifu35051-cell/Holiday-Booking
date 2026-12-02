package com.holidaybooking.backend.payment.application;

import com.holidaybooking.backend.shared.domain.DomainException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Keeps the six-digit wallet PIN separate from authentication passwords and callback keys. */
@Component
public class SandboxPinHasher {
    private static final String PREFIX = "p1:";
    private final PasswordEncoder bcrypt;

    private record Pepper(String id, SecretKeySpec key) {
        String prefix() {
            return PREFIX + id + ":";
        }
    }

    private final Pepper current;
    private final Pepper previous;

    public SandboxPinHasher(
            PasswordEncoder bcrypt,
            @Value("${booking.wallet-pin-pepper:}") String configuredPepper,
            @Value("${booking.wallet-pin-previous-pepper:}") String previousPepper) {
        this.bcrypt = bcrypt;
        current = loadPepper(configuredPepper);
        previous = loadPepper(previousPepper);
        if (previous != null && (current == null || previous.id().equals(current.id()))) {
            throw new IllegalArgumentException("Wallet PIN rotation requires two distinct keys");
        }
    }

    public String encode(long user, String pin) {
        return current == null
                ? bcrypt.encode(pin)
                : current.prefix() + bcrypt.encode(protect(current, user, pin));
    }

    public boolean matches(long user, String pin, String stored) {
        if (!stored.startsWith(PREFIX)) return bcrypt.matches(pin, stored);
        Pepper match = current;
        if (previous != null && stored.startsWith(previous.prefix())) match = previous;
        if (match == null || !stored.startsWith(match.prefix())) {
            throw DomainException.unavailable("支付密码验证密钥暂不可用");
        }
        return bcrypt.matches(protect(match, user, pin), stored.substring(match.prefix().length()));
    }

    public boolean needsUpgrade(String stored) {
        return current != null && !stored.startsWith(current.prefix());
    }

    private static Pepper loadPepper(String text) {
        if (text.isEmpty()) return null;
        if (!text.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("Wallet PIN keys must contain 64 hex digits");
        }
        byte[] key = HexFormat.of().parseHex(text);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key);
            return new Pepper(
                    HexFormat.of().formatHex(digest, 0, 8), new SecretKeySpec(key, "HmacSHA256"));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Wallet PIN key identifier unavailable", failure);
        }
    }

    private static String protect(Pepper pepper, long user, String pin) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(pepper.key());
            byte[] input =
                    ("holiday-booking:wallet-pin:" + user + ":" + pin)
                            .getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(mac.doFinal(input));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Wallet PIN HMAC unavailable", failure);
        }
    }
}
