package com.holidaybooking.backend.identity.infrastructure;

import com.holidaybooking.backend.identity.domain.RecoveryRepository;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Share the existing daily SMTP quota without storing reset codes in user mailboxes. */
@Repository
@RequiredArgsConstructor
public class RecoveryStore implements RecoveryRepository {
    private final JdbcClient jdbc;

    public boolean reserveEmail(LocalDate today, int limit) {
        return limit > 0
                && jdbc.sql(
                                        """
                update notification_quota
                set used_count=if(budget_date=?,used_count+1,1), budget_date=?
                where id=1 and (budget_date<>? or used_count<?)
                """)
                                .params(today, today, today, limit)
                                .update()
                        == 1;
    }

    public void revokeSessions(long userId) {
        jdbc.sql("delete from SPRING_SESSION where PRINCIPAL_NAME=?")
                .param(Long.toString(userId))
                .update();
    }
}
