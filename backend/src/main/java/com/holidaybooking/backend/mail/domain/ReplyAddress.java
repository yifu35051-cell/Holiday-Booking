package com.holidaybooking.backend.mail.domain;

import com.holidaybooking.backend.shared.config.BookingProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** The visible hotel mailbox stays fixed. Only replies bound to a sent message are imported. */
public final class ReplyAddress {
    private static final Pattern TAG = Pattern.compile(
            "\\[HB-([NM][1-9][0-9]{0,18})-([0-9a-f]{32})\\]");

    private ReplyAddress() {}

    public static String hotel(BookingProperties config, String fallback) {
        if (!config.getHotelReplyTo().isBlank()) return config.getHotelReplyTo();
        if (fallback == null || fallback.endsWith(".test") || fallback.endsWith(".local")) return null;
        return fallback;
    }

    public static String subject(BookingProperties config, String source, String address, String subject) {
        if (config.getHotelReplyTo().isBlank() || config.getReplyKey().isBlank()) return subject;
        return subject + " [HB-" + source + "-" + signature(config, source, address) + "]";
    }

    public static String verify(BookingProperties config, String subject, String sender) {
        if (subject == null || config.getReplyKey().isBlank()) return null;
        var tag = TAG.matcher(subject);
        if (!tag.find()) return null;
        byte[] expected = signature(config, tag.group(1), sender).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, tag.group(2).getBytes(StandardCharsets.US_ASCII))
                ? tag.group(1) : null;
    }

    private static String signature(BookingProperties settings, String source, String recipient) {
        String key = settings.getReplyKey();
        if (key.length() < 32) throw new IllegalStateException("Invalid reply key");
        String payload = source + "|" + recipient.strip().toLowerCase(Locale.ROOT);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(
                    mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)), 0, 16);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot sign hotel correspondence", failure);
        }
    }

    public static String instructions(BookingProperties config) {
        return config.getHotelReplyTo().isBlank()
                ? "\n\n如需回复，请登录酒店网站，在「我的邮箱」中选择「回复酒店」。"
                : "\n\n联系酒店前台与管理员\n"
                        + "请用收到本邮件的邮箱点击「回复」，保留主题中的 [HB-…] 标识。\n"
                        + "回复时请核对收件人，若未自动填入以下地址，请手动改为：\n"
                        + config.getHotelReplyTo()
                        + "\n请勿提供密码、验证码或支付信息。";
    }
}
