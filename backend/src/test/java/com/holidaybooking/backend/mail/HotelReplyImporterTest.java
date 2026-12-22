package com.holidaybooking.backend.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.holidaybooking.backend.identity.domain.*;
import com.holidaybooking.backend.mail.application.MailService;
import com.holidaybooking.backend.mail.domain.ReplyAddress;
import com.holidaybooking.backend.mail.infrastructure.HotelReplyImporter;
import com.holidaybooking.backend.shared.config.BookingProperties;
import com.holidaybooking.backend.support.CaseSpec;
import jakarta.mail.Session;
import jakarta.mail.internet.*;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;

class HotelReplyImporterTest {
    @Test
    @CaseSpec(input = "Signed QQ reply, replay and changed From address",
            expected = "Only the first message reaches the hotel inbox")
    void verifySenderAndPreventDuplicateDelivery() throws Exception {
        var settings = new BookingProperties();
        settings.setHotelReplyTo("desk@mail.example");
        settings.setReplyKey(UUID.randomUUID().toString());
        assertThat(ReplyAddress.instructions(settings)).contains("desk@mail.example", "回复");
        var mail = mock(MailService.class);
        var users = mock(IdentityRepository.class);
        var guest = mock(UserAccount.class);
        when(guest.getEmail()).thenReturn("guest@mail.example");
        when(guest.getId()).thenReturn(11L);
        when(guest.isEnabled()).thenReturn(true);
        when(users.byEmail(guest.getEmail())).thenReturn(Optional.of(guest));
        var importer = new HotelReplyImporter(settings, users, mail, Clock.systemUTC());
        var reply = new MimeMessage(Session.getInstance(new Properties()));
        reply.setFrom(new InternetAddress(guest.getEmail()));
        reply.setSubject("回复: " + ReplyAddress.subject(
                settings, "N5", guest.getEmail(), "Holiday Booking · 预订确认"), "UTF-8");
        reply.setText("Late arrival");
        reply.saveChanges();
        // Decode the folded MIME headers just as the incoming mail provider would.
        var wire = new java.io.ByteArrayOutputStream();
        reply.writeTo(wire);
        reply = new MimeMessage(Session.getInstance(new Properties()),
                new java.io.ByteArrayInputStream(wire.toByteArray()));
        assertThat(importer.accept(reply)).isTrue();
        assertThat(importer.accept(reply)).isFalse();
        reply.setFrom(new InternetAddress("stranger@mail.example"));
        assertThat(importer.accept(reply)).isFalse();
        verify(mail, times(1)).replyToHotel(eq(11L), eq("N5"), eq("Late arrival"), anyString());
    }
}
