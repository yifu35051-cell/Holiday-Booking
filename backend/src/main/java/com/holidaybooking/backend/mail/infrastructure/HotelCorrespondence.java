package com.holidaybooking.backend.mail.infrastructure;

import com.holidaybooking.backend.mail.domain.EmailSender;
import com.holidaybooking.backend.shared.config.BookingProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.web.util.HtmlUtils;

/** DirectMail remains the sender. Only an authenticated guest can reply on the portal. */
final class HotelCorrespondence {
    private HotelCorrespondence() {}

    static boolean hasLink(BookingProperties settings, EmailSender.Message mail) {
        return mail.hotelSource() != null && mail.hotelSource().matches("[NM][1-9][0-9]{0,18}")
                && !settings.getHotelPortal().isBlank();
    }

    static void send(JavaMailSender sender, BookingProperties settings, EmailSender.Message mail) {
        var message = sender.createMimeMessage();
        try {
            URI base = URI.create(settings.getHotelPortal());
            if (!"https".equals(base.getScheme()) || base.getHost() == null || base.getUserInfo() != null)
                throw new IllegalArgumentException("Expected HTTPS hotel portal");
            // The ID selects a letter. It never grants access to it.
            String link = base.resolve("/customer/mail/reply/" + mail.hotelSource()).toASCIIString();
            var helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            var hotel = new InternetAddress(settings.getEmailFrom(), true);
            hotel.setPersonal("Holiday Booking", StandardCharsets.UTF_8.name());
            helper.setFrom(hotel);
            helper.setReplyTo(hotel);
            helper.setTo(mail.recipient());
            helper.setSubject(mail.subject());
            helper.setText(mail.body() + "\n\n请在酒店网站回复，直接回邮无法送达。\n" + link,
                    html(mail.body(), link));
        } catch (MessagingException | UnsupportedEncodingException | IllegalArgumentException invalid) {
            throw new MailPreparationException("Cannot prepare hotel correspondence", invalid);
        }
        sender.send(message);
    }

    private static String html(String body, String link) {
        String content = HtmlUtils.htmlEscape(body).replace("\r\n", "\n").replace("\n", "<br>");
        return """
                <!doctype html><html lang="zh-CN"><body style="margin:0;background:#f5f3ed">
                <div style="max-width:590px;margin:18px auto;background:white;padding:30px;color:#193e39;font:16px/1.7 Arial,sans-serif">
                  <div style="font:24px Georgia,serif;padding-bottom:16px;border-bottom:1px solid #dedace">Holiday Booking</div>
                  <p style="overflow-wrap:anywhere">%s</p>
                  <a href="%s" style="display:inline-block;background:#164c42;color:white;text-decoration:none;padding:11px 23px;border-radius:6px">回复酒店</a>
                  <p style="font-size:14px;color:#536661">点击上方按钮联系前台与管理员，或登录酒店网站，在「我的邮箱」打开本信并选择「回复酒店」。此地址仅用于发信，直接回邮无法送达。</p>
                </div></body></html>
                """.formatted(content, HtmlUtils.htmlEscape(link));
    }
}
