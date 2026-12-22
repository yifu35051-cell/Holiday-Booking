package com.holidaybooking.backend.mail.infrastructure;

import com.holidaybooking.backend.identity.domain.IdentityRepository;
import com.holidaybooking.backend.identity.domain.UserAccount;
import com.holidaybooking.backend.mail.application.MailService;
import com.holidaybooking.backend.mail.domain.ReplyAddress;
import com.holidaybooking.backend.shared.application.RequestFingerprint;
import com.holidaybooking.backend.shared.config.BookingProperties;
import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.search.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Read signed replies only. No SMTP submission, mailbox mutations or application actions. */
@Component
@RequiredArgsConstructor
@Slf4j
public class HotelReplyImporter {
    private final BookingProperties settings;
    private final IdentityRepository accounts;
    private final MailService mail;
    private final Clock clock;
    private final Set<String> processed = new LinkedHashSet<>();

    @Scheduled(fixedDelay = 60000, initialDelay = 12000)
    public void poll() {
        if (!settings.isJobsEnabled() || settings.getImapSecretFile().isBlank()
                || settings.getHotelReplyTo().isBlank() || settings.getReplyKey().isBlank()
                || settings.getImapHost().isBlank()) return;
        Path secret = Path.of(settings.getImapSecretFile());
        if (!Files.isRegularFile(secret, LinkOption.NOFOLLOW_LINKS)) return;
        Properties options = new Properties();
        options.setProperty("mail.imaps.ssl.checkserveridentity", "true");
        options.setProperty("mail.imaps.connectiontimeout", "6000");
        options.setProperty("mail.imaps.timeout", "10000");
        options.setProperty("mail.imaps.writetimeout", "10000");
        options.setProperty("mail.imaps.peek", "true");
        try (Store store = Session.getInstance(options).getStore("imaps")) {
            store.connect(settings.getImapHost(), 993, settings.getHotelReplyTo(),
                    Files.readString(secret).strip());
            try (Folder inbox = store.getFolder("INBOX")) {
                inbox.open(Folder.READ_ONLY);
                Date since = Date.from(clock.instant().minus(Duration.ofDays(30)));
                var matches = inbox.search(new AndTerm(new SubjectTerm("[HB-"),
                        new ReceivedDateTerm(ComparisonTerm.GE, since)));
                int added = 0;
                for (int i = matches.length - 1; i >= 0 && added < 30; i--) {
                    try {
                        if (accept(matches[i])) added++;
                    } catch (Exception failure) {
                        log.warn("Hotel reply deferred ({})", failure.getClass().getSimpleName());
                    }
                }
                if (added > 0) log.info("Hotel replies processed count={}", added);
            }
        } catch (Exception failure) {
            log.warn("Hotel inbox sync unavailable ({})", failure.getClass().getSimpleName());
        }
    }

    public boolean accept(Message message) throws Exception {
        var from = message.getFrom();
        if (from == null || from.length != 1 || !(from[0] instanceof InternetAddress sender))
            return false;
        var email = UserAccount.normalize(sender.getAddress());
        String source = ReplyAddress.verify(settings, message.getSubject(), email);
        if (source == null || message.getSize() > 2_000_000) return false;
        String[] flags = message.getHeader("Auto-Submitted");
        if (flags != null && !flags[0].equalsIgnoreCase("no")) return false;
        String[] ids = message.getHeader("Message-ID");
        if (ids == null || ids.length != 1 || ids[0].isBlank()) return false;
        String key = RequestFingerprint.hash("replyKey", source + "|" + email + "|" + ids[0]);
        if (processed.contains(key)) return false;
        var user = accounts.byEmail(email).filter(u -> u.getEmail().equals(email) && u.isEnabled());
        if (user.isEmpty()) return false;
        String body = text(message, 0).strip();
        if (body.isEmpty()) return false;
        if (body.length() > 10000) body = body.substring(0, 9940) + "\n[内容截断，请查阅酒店邮箱]";
        mail.replyToHotel(user.get().getId(), source, body, key);
        if (processed.size() >= 2000) processed.remove(processed.iterator().next());
        processed.add(key);
        return true;
    }

    private String text(Part part, int depth) throws Exception {
        if (depth > 5 || Part.ATTACHMENT.equalsIgnoreCase(part.getDisposition())
                || part.getFileName() != null) return "";
        if (part.isMimeType("text/plain")) return part.getContent().toString();
        if (part.isMimeType("text/html")) {
            // Never render untrusted HTML or fetch remote images in the staff portal.
            return part.getContent().toString()
                    .replaceAll("(?is)<(script|style)\\b[^>]*>.*?</\\1>", "")
                    .replaceAll("(?i)<br\\s*/?>|</p>|</div>", "\n")
                    .replaceAll("<[^>]{1,4096}>", "")
                    .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
                    .replace("&amp;", "&");
        }
        if (!part.isMimeType("multipart/*")) return "";
        Multipart parts = (Multipart) part.getContent();
        for (int i = 0; i < Math.min(20, parts.getCount()); i++) {
            var content = text(parts.getBodyPart(i), depth + 1);
            if (!content.isBlank()) return content;
        }
        return "";
    }
}
