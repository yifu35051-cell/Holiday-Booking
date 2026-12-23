package com.holidaybooking.backend.identity.domain;

import java.time.LocalDate;

/** Account recovery shares the SMTP quota and invalidates existing sessions on reset. */
public interface RecoveryRepository {
    boolean reserveEmail(LocalDate today, int limit);

    void revokeSessions(long userId);
}
