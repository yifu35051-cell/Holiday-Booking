package com.holidaybooking.backend.payment.infrastructure;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.HexFormat;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** HMAC binds the exact callback bytes to a timestamp; only backend workers have this key. */
@Component
@ConditionalOnProperty(name = "booking.payment-mode", havingValue = "wiremock")
public class SandboxEventSignature
        implements com.holidaybooking.backend.payment.domain.SandboxCallbackAuthenticator {
    private static final Pattern TIMESTAMP = Pattern.compile("[0-9]{1,19}");
    private static final Pattern SIGNATURE = Pattern.compile("[0-9a-fA-F]{64}");
    private final byte[] key;
    private final byte[] previousKey;
    private final Clock clock;

    public SandboxEventSignature(
            @Value("${booking.wiremock.callback-secret}") String secret,
            @Value("${booking.wiremock.callback-previous-secret:}") String previousSecret,
            Clock clock) {
        key = loadKey(secret);
        previousKey = previousSecret.isEmpty() ? null : loadKey(previousSecret);
        if (previousKey != null && MessageDigest.isEqual(key, previousKey)) {
            throw new IllegalArgumentException("Callback rotation requires two distinct keys");
        }
        this.clock = clock;
    }

    private static byte[] loadKey(String secret) {
        if (secret.length() < 32 || secret.startsWith("REPLACE_"))
            throw new IllegalArgumentException(
                    "WIREMOCK_CALLBACK_SECRET needs at least 32 random characters");
        return secret.getBytes(StandardCharsets.UTF_8);
    }

    public String sign(String timestamp, byte[] body) {
        return HexFormat.of().formatHex(mac(key, timestamp, body));
    }

    private static byte[] mac(byte[] key, String timestamp, byte[] body) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            mac.update((timestamp + "\n").getBytes(StandardCharsets.US_ASCII));
            return mac.doFinal(body);
        } catch (java.security.GeneralSecurityException impossible) {
            throw new IllegalStateException("HMAC unavailable", impossible);
        }
    }

    public boolean verify(String timestamp, byte[] body, String signature) {
        if (!TIMESTAMP.matcher(timestamp).matches() || !SIGNATURE.matcher(signature).matches()) {
            return false;
        }
        try {
            long seconds = Long.parseLong(timestamp);
            long now = clock.instant().getEpochSecond();
            if (seconds < now - 300 || seconds > now + 300) return false;
            byte[] supplied = HexFormat.of().parseHex(signature);
            boolean valid = MessageDigest.isEqual(mac(key, timestamp, body), supplied);
            if (previousKey != null) {
                valid |= MessageDigest.isEqual(mac(previousKey, timestamp, body), supplied);
            }
            return valid;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
