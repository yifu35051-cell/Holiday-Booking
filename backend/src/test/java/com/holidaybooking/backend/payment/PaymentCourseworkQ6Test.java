package com.holidaybooking.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.holidaybooking.backend.payment.coursework.BookingPriceLookup;
import com.holidaybooking.backend.payment.coursework.Payment;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Q6.2 test cases verifying Payment.processPayment() normal paths and exception paths. */
@Tag("channels")
class PaymentCourseworkQ6Test {
    @BeforeEach
    void setUp() {
        BookingPriceLookup.clear();
        BookingPriceLookup.registerPrice(101, new BigDecimal("200.10"));
    }

    @AfterEach
    void tearDown() {
        BookingPriceLookup.clear();
    }

    @Test
    void alipayWithMatchingAmountProcessesSuccessfully() {
        Payment payment = new Payment(1, 101, 200.10, "Alipay");

        assertThat(payment.processPayment()).isTrue();
        assertThat(payment.isProcessed()).isTrue();
        assertThat(payment.getAmount()).isEqualTo(200.10);
    }

    @Test
    void wechatWithMatchingAmountProcessesSuccessfully() {
        Payment payment = new Payment(2, 101, 200.10, "Wechat");

        assertThat(payment.processPayment()).isTrue();
        assertThat(payment.isProcessed()).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"alipay", "WeChat", "WECHAT", "Cash", "CreditCard"})
    void unsupportedPaymentMethodThrowsAndLeavesUnprocessed(String invalidMethod) {
        Payment payment = new Payment(3, 101, 200.10, invalidMethod);

        assertThatThrownBy(payment::processPayment)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Alipay");
        assertThat(payment.isProcessed()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(
            doubles = {
                199.99,
                200.09,
                200.11,
                200.105,
                0.0,
                -50.0,
                Double.NaN,
                Double.POSITIVE_INFINITY
            })
    void mismatchedOrInvalidAmountThrowsAndLeavesUnprocessed(double invalidAmount) {
        Payment payment = new Payment(4, 101, invalidAmount, "Alipay");

        assertThatThrownBy(payment::processPayment).isInstanceOf(IllegalArgumentException.class);
        assertThat(payment.isProcessed()).isFalse();
    }

    @Test
    void unknownBookingPriceThrowsAndLeavesUnprocessed() {
        Payment payment = new Payment(5, 999, 200.10, "Wechat");

        assertThatThrownBy(payment::processPayment)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("999");
        assertThat(payment.isProcessed()).isFalse();
    }
}
