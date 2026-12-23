package com.holidaybooking.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.holidaybooking.backend.mail.domain.EmailSender;
import com.holidaybooking.backend.shared.config.BookingProperties;
import com.holidaybooking.backend.support.BusinessTestSupport;
import com.holidaybooking.backend.support.CaseSpec;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Exercise the real MySQL lookup after the booking and task-claim transactions have ended. */
@Tag("channels")
class RegisteredConfirmationTest extends BusinessTestSupport {
    @MockitoBean JavaMailSender smtp;
    @Autowired EmailSender adapter;
    @Autowired BookingProperties settings;

    @Test
    @CaseSpec(
            input = "Two paid stays, accounts registered before and after enabling dynamic recipients",
            expected = "Both confirmations sent once outside transactions. Unknown address rejected.")
    void existingAndNewAccountsReceiveOneConfirmationEach() {
        String first = UUID.randomUUID() + "@mail.example";
        String second = UUID.randomUUID() + "@mail.example";
        long existing = register(first);
        settings.setEmailMode("smtp");
        settings.setEmailFrom("hotel@mail.example");
        settings.setEmailAllowlist(List.of("operator@mail.example"));
        settings.setEmailAllowRegistered(true);
        long recent = register(second);
        long a = paidBooking(existing, first);
        long b = paidBooking(recent, second);

        doAnswer(call -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                    return null;
                })
                .when(smtp).send(any(SimpleMailMessage.class));
        notifications.dispatch();
        notifications.dispatch();
        assertThat(jdbc.sql("select state from notification_task where booking_id in (?,?)"
                                + " and task_type='CONFIRMATION'")
                        .params(a, b).query(String.class).list())
                .containsExactly("SENT", "SENT");

        var unknown = new EmailSender.Message(null, "missing@mail.example", "test", "body");
        assertThat(adapter.sendMessage(unknown).outcome()).isEqualTo(EmailSender.Outcome.FAILED);
        var sent = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp, times(2)).send(sent.capture());
        assertThat(sent.getAllValues()).extracting(message -> message.getTo()[0])
                .containsExactlyInAnyOrder(first, second);
    }

    private long register(String email) {
        return Long.parseLong(identity.register(email, UUID.randomUUID().toString(), "Guest").id());
    }

    private long paidBooking(long customer, String email) {
        var quote = quote(customer, type(customer, 1));
        var stay = bookings.create(
                customer, Long.parseLong(quote.id()), "Guest", email, "13800000000",
                UUID.randomUUID().toString());
        pay(customer, stay.paymentOrderId(), stay.totalAmount(), "Alipay");
        return Long.parseLong(stay.id());
    }
}
