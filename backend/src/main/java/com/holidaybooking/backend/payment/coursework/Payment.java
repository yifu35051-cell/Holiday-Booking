package com.holidaybooking.backend.payment.coursework;

import java.math.BigDecimal;

/**
 * Standalone CS1530 Stage 4 Q6 implementation preserving the exact required fields, constructor,
 * and method signatures from the official assignment template.
 */
public class Payment {
    private int paymentID;
    private int bookingID;
    private double amount;
    private String paymentMethod; // Example: "Alipay", "Wechat"
    private boolean isProcessed;

    public Payment(int paymentID, int bookingID, double amount, String paymentMethod) {
        this.paymentID = paymentID;
        this.bookingID = bookingID;
        this.amount = amount;
        this.paymentMethod = paymentMethod;
        this.isProcessed = false;
    }

    public boolean processPayment() throws IllegalArgumentException {
        // Q6.1 - Fill in the Code
        if (!"Alipay".equals(paymentMethod) && !"Wechat".equals(paymentMethod)) {
            throw new IllegalArgumentException(
                    "Unsupported payment method: must be \"Alipay\" or \"Wechat\"");
        }
        if (!Double.isFinite(amount) || amount <= 0.0) {
            throw new IllegalArgumentException("Payment amount must be a positive finite number");
        }
        BigDecimal submitted = BigDecimal.valueOf(amount);
        if (submitted.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Payment amount must have at most 2 decimal places");
        }
        BigDecimal expectedPrice = BookingPriceLookup.requirePrice(bookingID);
        if (submitted.compareTo(expectedPrice) != 0) {
            throw new IllegalArgumentException(
                    "Payment amount does not match the price to be paid");
        }
        this.isProcessed = true;
        return true;
    }

    public boolean isProcessed() {
        return isProcessed;
    }

    public double getAmount() {
        return amount;
    }
}
