package io.github.callistocode443.roombooking.booking;

import java.sql.Timestamp;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BookingCancellation {
    private final JdbcTemplate jdbc;

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelFuture(long owner, long actor, Instant now) {
        Timestamp time = Timestamp.from(now);
        jdbc.update("""
                UPDATE bookings SET status = 'CANCELLED', cancelled_by = ?, cancelled_at = ?,
                    updated_at = ?, version = version + 1
                WHERE organizer_id = ? AND status = 'ACTIVE' AND finished_at IS NULL AND start_at > ?
                """, actor, time, time, owner, time);
    }
}
