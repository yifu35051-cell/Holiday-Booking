package com.holidaybooking.backend.payment.coursework;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lookup seam for the standalone CS1530 Stage 4 Q6 Payment exercise. The assignment's fixed Payment
 * constructor does not pass the expected booking price, so Q6.1 queries the trusted booking price
 * through this helper without altering the required class signature.
 */
public final class BookingPriceLookup {
    private static final Map<Integer, BigDecimal> PRICES = new ConcurrentHashMap<>();

    private BookingPriceLookup() {}

    public static void registerPrice(int bookingId, BigDecimal expectedPrice) {
        if (expectedPrice == null || expectedPrice.signum() <= 0) {
            throw new IllegalArgumentException("Expected booking price must be positive");
        }
        PRICES.put(bookingId, expectedPrice);
    }

    public static BigDecimal requirePrice(int bookingId) {
        BigDecimal price = PRICES.get(bookingId);
        if (price == null) {
            throw new IllegalArgumentException(
                    "No expected price registered for bookingID=" + bookingId);
        }
        return price;
    }

    public static void clear() {
        PRICES.clear();
    }
}
