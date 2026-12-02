package com.holidaybooking.backend.integration;

import static com.holidaybooking.backend.support.TestEvidence.actual;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.holidaybooking.backend.booking.application.BookingChangeService;
import com.holidaybooking.backend.booking.application.BookingService.BookingView;
import com.holidaybooking.backend.identity.domain.UserAccount;
import com.holidaybooking.backend.mail.application.MailDeliveryService;
import com.holidaybooking.backend.mail.application.MailService;
import com.holidaybooking.backend.mail.domain.EmailSender;
import com.holidaybooking.backend.shared.config.BookingProperties;
import com.holidaybooking.backend.support.BusinessTestSupport;
import com.holidaybooking.backend.support.CaseSpec;
import com.holidaybooking.backend.support.TestEvidence;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Remaining HTTP and shared mail-budget contracts against the isolated MySQL test schema. */
@AutoConfigureMockMvc
class RemainingApiIntegrationTest extends BusinessTestSupport {
    @Autowired MockMvc mvc;
    @Autowired MailService mail;
    @Autowired MailDeliveryService delivery;
    @Autowired BookingChangeService changes;
    @Autowired BookingProperties settings;
    @MockitoBean EmailSender transport;

    long customer;
    long staff;
    long admin;
    long outsider;

    @BeforeEach
    void setUpActors() {
        customer = user();
        staff = user();
        admin = user();
        outsider = user();
        identity.changeRole(customer, staff, UserAccount.Role.STAFF);
        identity.changeRole(customer, admin, UserAccount.Role.ADMIN);
        when(transport.sendMessage(any())).thenReturn(new EmailSender.Result(EmailSender.Outcome.SENT, null));
    }

    @Test
    @CaseSpec(input = "Staff creates a block, tries the same dates again, releases it and changes room activity; customer and no-CSRF controls",
            expected = "Valid operations succeed, overlap is 409, missing authorization or CSRF is 403, and exactly one block is retained as released")
    void staffRoomLifecycleAndConflict() throws Exception {
        var room = catalog.createRoom(admin, type(admin, 0), "QA-" + UUID.randomUUID().toString().substring(0, 12));
        String url = "/api/v1/admin/rooms/" + room.id();
        String body = "{\"start\":\"2026-11-10\",\"end\":\"2026-11-12\",\"reason\":\"Fixture\"}";
        mvc.perform(json(post(url + "/blocks"), customer, body, true)).andDo(TestEvidence::http).andExpect(status().isForbidden());
        mvc.perform(json(post(url + "/blocks"), staff, body, false)).andDo(TestEvidence::http).andExpect(status().isForbidden());
        mvc.perform(json(post(url + "/blocks"), staff, body, true)).andDo(TestEvidence::http).andExpect(status().isOk());
        var ids = jdbc.sql("select id from room_block where room_id=?").param(room.id()).query(Long.class).list();
        assertThat(ids).hasSize(1);
        mvc.perform(json(post(url + "/blocks"), staff, body, true)).andDo(TestEvidence::http).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/admin/room-blocks/" + ids.getFirst()).with(actor(staff)).with(csrf()))
                .andDo(TestEvidence::http).andExpect(status().isOk());
        assertThat(jdbc.sql("select released from room_block where id=?").param(ids.getFirst()).query(Boolean.class).single()).isTrue();
        mvc.perform(json(patch(url + "/active"), staff, "{\"active\":false}", true))
                .andDo(TestEvidence::http).andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(false));
        mvc.perform(json(patch(url + "/active"), staff, "{\"active\":true}", true))
                .andDo(TestEvidence::http).andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(true));
        mvc.perform(delete(url).with(actor(staff)).with(csrf()))
                .andDo(TestEvidence::http).andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(false));
        assertThat(actual(jdbc.sql("select count(*) from room_block where room_id=?").param(room.id()).query(Long.class).single())).isEqualTo(1);
    }

    @Test
    @CaseSpec(input = "Administrator retires a membership plan, then a paying customer cancels and loads the change and refund independently",
            expected = "Staff cannot retire the plan; customer can read and refresh their own refund only; exactly one refund reaches the ledger")
    void planRetirementAndRefundOwnership() throws Exception {
        String planBody = "{\"name\":\"Fixture plan\",\"fee\":20,\"discountRatio\":0.9,\"durationDays\":90}";
        mvc.perform(json(post("/api/v1/admin/membership-plans"), admin, planBody, true)).andDo(TestEvidence::http).andExpect(status().isOk());
        long plan = jdbc.sql("select max(id) from membership_plan where name='Fixture plan'").query(Long.class).single();
        String planUrl = "/api/v1/admin/membership-plans/" + plan;
        mvc.perform(delete(planUrl).with(actor(staff)).with(csrf())).andDo(TestEvidence::http).andExpect(status().isForbidden());
        mvc.perform(delete(planUrl).with(actor(admin))).andDo(TestEvidence::http).andExpect(status().isForbidden());
        mvc.perform(delete(planUrl).with(actor(admin)).with(csrf())).andDo(TestEvidence::http).andExpect(status().isOk());
        assertThat(jdbc.sql("select active from membership_plan where id=?").param(plan).query(Boolean.class).single()).isFalse();

        var booking = paidBooking();
        long id = Long.parseLong(booking.id());
        var quote = changes.quoteCancellation(customer, id);
        var change = changes.submit(customer, id, Long.parseLong(quote.id()), "CANCEL", key());
        var refund = change.refunds().getFirst();
        String detail = "/api/v1/bookings/" + id + "/changes/" + change.id();
        String refundUrl = "/api/v1/refunds/" + refund.id();
        mvc.perform(get(detail).with(actor(customer))).andDo(TestEvidence::http).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(change.id()));
        mvc.perform(get(detail).with(actor(outsider))).andDo(TestEvidence::http).andExpect(status().isNotFound());
        mvc.perform(get(refundUrl).with(actor(outsider))).andDo(TestEvidence::http).andExpect(status().isNotFound());
        mvc.perform(get(refundUrl).with(actor(customer))).andDo(TestEvidence::http).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("PENDING"));
        mvc.perform(post(refundUrl + "/refresh").with(actor(outsider)).with(csrf())).andDo(TestEvidence::http).andExpect(status().isNotFound());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(refundUrl + "/refresh").with(actor(customer)).with(csrf())).andDo(TestEvidence::http)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.state").value("SUCCEEDED"));
        }
        assertThat(actual(jdbc.sql("select count(*) from mock_refund where request_no=?").param(refund.requestNo()).query(Long.class).single())).isEqualTo(1);
    }

    @Test
    @CaseSpec(input = "Recipient reads and archives a delivered message, then owner and admin retry separate UNKNOWN messages",
            expected = "Only valid owners or admins can act; unread count changes only for recipient; retry requires CSRF and explicit acknowledgement")
    void mailboxReadVisibilityAndRecoveryContracts() throws Exception {
        var sent = sendMail();
        long id = Long.parseLong(sent.id().substring(1));
        jdbc.sql("update mail_message set state='SENT', delivered_at=UTC_TIMESTAMP(6) where id=?").param(id).update();
        String path = "/api/v1/mail/messages/" + sent.id();
        String unread = "/api/v1/mail/unread-count";
        mvc.perform(get(path).with(actor(outsider))).andDo(TestEvidence::http).andExpect(status().isNotFound());
        mvc.perform(get(path).with(actor(staff))).andDo(TestEvidence::http).andExpect(status().isOk()).andExpect(jsonPath("$.data.body").value("Fixture body"));
        mvc.perform(get(unread).with(actor(staff))).andDo(TestEvidence::http).andExpect(jsonPath("$.data.count").value(1));
        mvc.perform(json(put(path + "/read"), staff, "{\"read\":true}", true)).andDo(TestEvidence::http).andExpect(status().isOk());
        mvc.perform(get(unread).with(actor(staff))).andDo(TestEvidence::http).andExpect(jsonPath("$.data.count").value(0));
        for (boolean deleted : new boolean[] {true, false}) {
            mvc.perform(json(put(path + "/visibility"), staff, "{\"folder\":\"INBOX\",\"deleted\":" + deleted + "}", true))
                    .andDo(TestEvidence::http).andExpect(status().isOk());
            assertThat(jdbc.sql("select recipient_deleted from mail_message where id=?").param(id).query(Boolean.class).single()).isEqualTo(deleted);
        }
        mvc.perform(get("/api/v1/admin/mail/messages/" + sent.id()).with(actor(admin))).andDo(TestEvidence::http).andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/mail/messages/" + sent.id()).with(actor(staff))).andDo(TestEvidence::http).andExpect(status().isForbidden());

        for (boolean adminAction : new boolean[] {false, true}) {
            var uncertain = sendMail();
            long uncertainId = Long.parseLong(uncertain.id().substring(1));
            jdbc.sql("update mail_message set state='UNKNOWN' where id=?").param(uncertainId).update();
            String retry = (adminAction ? "/api/v1/admin/mail/messages/" : "/api/v1/mail/messages/") + uncertain.id() + "/retry";
            long allowed = adminAction ? admin : customer;
            mvc.perform(json(post(retry), outsider, ack(true), true)).andDo(TestEvidence::http).andExpect(status().is4xxClientError());
            mvc.perform(json(post(retry), allowed, ack(true), false)).andDo(TestEvidence::http).andExpect(status().isForbidden());
            mvc.perform(json(post(retry), allowed, ack(false), true)).andDo(TestEvidence::http).andExpect(status().isConflict());
            mvc.perform(json(post(retry), allowed, ack(true), true)).andDo(TestEvidence::http).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.state").value("READY"));
            mvc.perform(json(post(retry), allowed, ack(true), true)).andDo(TestEvidence::http).andExpect(status().isConflict());
            jdbc.sql("update mail_message set state='FAILED' where id=?").param(uncertainId).update();
            mvc.perform(json(post(retry), allowed, ack(false), true)).andDo(TestEvidence::http).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.state").value("READY"));
        }
        verifyNoInteractions(transport);
    }

    @Test
    @CaseSpec(input = "Seed one UNKNOWN notification, one payment exception and an exhausted recovery entry",
            expected = "Only allowed roles with CSRF can acknowledge, review and release; original payment stays pending and each action is audited")
    void adminAndStaffRecoveryDoesNotForcePayment() throws Exception {
        var booking = paidBooking();
        long notice = confirmation(booking.id());
        jdbc.sql("update notification_task set state='UNKNOWN' where id=?").param(notice).update();
        String retry = "/api/v1/admin/notifications/" + notice + "/retry";
        mvc.perform(json(post(retry), customer, ack(true), true)).andDo(TestEvidence::http).andExpect(status().isForbidden());
        mvc.perform(json(post(retry), staff, ack(true), false)).andDo(TestEvidence::http).andExpect(status().isForbidden());
        mvc.perform(json(post(retry), staff, ack(false), true)).andDo(TestEvidence::http).andExpect(status().isConflict());
        mvc.perform(json(post(retry), staff, ack(true), true)).andDo(TestEvidence::http).andExpect(status().isOk());
        mvc.perform(json(post(retry), staff, ack(true), true)).andDo(TestEvidence::http).andExpect(status().isConflict());
        jdbc.sql("update notification_task set state='FAILED' where id=?").param(notice).update();
        mvc.perform(json(post(retry), staff, ack(false), true)).andDo(TestEvidence::http).andExpect(status().isOk());

        var next = newBooking();
        long order = Long.parseLong(next.paymentOrderId());
        var attempt = payments.start(customer, order, next.totalAmount(), "Alipay", key()).attempts().getFirst();
        jdbc.sql("insert into payment_exception(payment_order_id,attempt_id,reason,status,created_at) values(?,?,'FIXTURE','OPEN',UTC_TIMESTAMP(6))")
                .params(order, Long.parseLong(attempt.id())).update();
        long exception = jdbc.sql("select id from payment_exception where payment_order_id=?").param(order).query(Long.class).single();
        String review = "/api/v1/admin/payment-exceptions/" + exception + "/review";
        String note = "{\"note\":\"Checked fixture ledger\"}";
        mvc.perform(json(post(review), staff, note, true)).andDo(TestEvidence::http).andExpect(status().isForbidden());
        mvc.perform(json(post(review), admin, note, false)).andDo(TestEvidence::http).andExpect(status().isForbidden());
        mvc.perform(json(post(review), admin, note, true)).andDo(TestEvidence::http).andExpect(status().isOk());
        mvc.perform(json(post(review), admin, note, true)).andDo(TestEvidence::http).andExpect(status().isConflict());
        assertThat(jdbc.sql("select reviewed_by from payment_exception where id=? and status='REVIEWED'").param(exception).query(Long.class).single()).isEqualTo(admin);

        long bookingId = Long.parseLong(booking.id());
        var cancellation = changes.quoteCancellation(customer, bookingId);
        var refund = changes.submit(customer, bookingId, Long.parseLong(cancellation.id()), "CANCEL", key()).refunds().getFirst();
        String base = "/api/v1/admin/integrations/recovery";
        mvc.perform(get(base).with(actor(staff))).andDo(TestEvidence::http).andExpect(status().isForbidden());
        mvc.perform(post(base + "/bad-key/release").with(actor(admin)).with(csrf())).andDo(TestEvidence::http).andExpect(status().isNotFound());
        for (String recoveryKey : new String[] {"PAYMENT:" + order, "REFUND:" + refund.id()}) {
            jdbc.sql("insert into integration_recovery(operation_key,attempts,next_attempt_at,manual_review) values(?,8,UTC_TIMESTAMP(6),true)")
                    .param(recoveryKey).update();
            mvc.perform(get(base).with(actor(admin))).andDo(TestEvidence::http).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[?(@.key == '" + recoveryKey + "')]").isNotEmpty());
            String release = base + "/" + recoveryKey + "/release";
            mvc.perform(post(release).with(actor(staff)).with(csrf())).andDo(TestEvidence::http).andExpect(status().isForbidden());
            mvc.perform(post(release).with(actor(admin))).andDo(TestEvidence::http).andExpect(status().isForbidden());
            mvc.perform(post(release).with(actor(admin)).with(csrf())).andDo(TestEvidence::http).andExpect(status().isOk());
            assertThat(actual(jdbc.sql("select attempts from integration_recovery where operation_key=?").param(recoveryKey).query(Integer.class).single())).isZero();
            assertThat(jdbc.sql("select manual_review from integration_recovery where operation_key=?").param(recoveryKey).query(Boolean.class).single()).isFalse();
        }
        assertThat(payments.get(customer, order).status()).isEqualTo("PENDING");
        assertThat(jdbc.sql("select state from refund_request where id=?").param(Long.parseLong(refund.id())).query(String.class).single()).isEqualTo("PENDING");
        assertThat(jdbc.sql("select action from audit_log where actor_id in (?,?) and action in ('RETRY_EMAIL','REVIEW_PAYMENT_EXCEPTION','RECOVERY_RELEASE')")
                .params(staff, admin).query(String.class).list())
                .containsExactlyInAnyOrder("RETRY_EMAIL", "RETRY_EMAIL", "REVIEW_PAYMENT_EXCEPTION", "RECOVERY_RELEASE", "RECOVERY_RELEASE");
        verifyNoInteractions(transport);
    }

    @Test
    @CaseSpec(input = "Shared daily quota 5, used 3, two queued personal messages and a due confirmation",
            expected = "One personal send reaches 4; the other waits without an attempt; the reserved confirmation reaches 5")
    void personalMailCannotConsumeTheNotificationReserve() {
        int originalLimit = settings.getEmailDailyLimit();
        settings.setEmailDailyLimit(5);
        try {
            jdbc.sql("update mail_message set state='FAILED' where state in ('READY','RETRY')").update();
            jdbc.sql("update notification_task set state='SKIPPED' where state in ('READY','RETRY')").update();
            var first = sendMail();
            var waiting = sendMail();
            long notice = confirmation(paidBooking().id());
            var day = clock.instant().atZone(settings.getZone()).toLocalDate();
            jdbc.sql("update notification_quota set budget_date=?,used_count=3 where id=1").param(day).update();
            delivery.dispatch();
            assertThat(mail.get(customer, first.id()).state()).isEqualTo("SENT");
            assertThat(mail.get(customer, waiting.id()).state()).isEqualTo("READY");
            assertThat(jdbc.sql("select attempts from mail_message where id=?").param(Long.parseLong(waiting.id().substring(1))).query(Integer.class).single()).isZero();
            notifications.dispatch();
            assertThat(jdbc.sql("select state from notification_task where id=?").param(notice).query(String.class).single()).isEqualTo("SENT");
            assertThat(actual(jdbc.sql("select used_count from notification_quota where id=1").query(Integer.class).single())).isEqualTo(5);
            verify(transport, times(2)).sendMessage(any());
        } finally {
            settings.setEmailDailyLimit(originalLimit);
            jdbc.sql("update notification_quota set used_count=0 where id=1").update();
        }
    }

    private BookingView newBooking() {
        return book(customer, Long.parseLong(quote(customer, type(admin, 1)).id()), key());
    }

    private BookingView paidBooking() {
        var booking = newBooking();
        pay(customer, booking.paymentOrderId(), booking.totalAmount(), "Alipay");
        return booking;
    }

    private long confirmation(String bookingId) {
        return jdbc.sql("select id from notification_task where booking_id=? and task_type='CONFIRMATION'")
                .param(Long.parseLong(bookingId)).query(Long.class).single();
    }

    private MailService.View sendMail() {
        String email = jdbc.sql("select email from user_account where id=?").param(staff).query(String.class).single();
        return mail.send(customer, email, "Fixture subject", "Fixture body", null, key());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, long id, String body, boolean validCsrf) {
        request.with(actor(id)).contentType(MediaType.APPLICATION_JSON).content(body);
        if (validCsrf) request.with(csrf());
        return request;
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor actor(long id) {
        return SecurityMockMvcRequestPostProcessors.user(Long.toString(id));
    }

    private static String ack(boolean value) { return "{\"acknowledgeUnknown\":" + value + "}"; }
    private static String key() { return UUID.randomUUID().toString(); }
}
