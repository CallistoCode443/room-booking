package io.github.callistocode443.roombooking.administration;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import java.sql.Timestamp;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RoomPolicy {
    private final JdbcTemplate jdbc;
    private final Clock clock;

    // Вызывается после блокировки комнаты, чтобы не пропустить параллельное бронирование.
    public void check(long roomId, Integer reducedCapacity) {
        var blocked = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM bookings WHERE room_id = ? AND status = 'ACTIVE'
                    AND COALESCE(finished_at, end_at) > ?
                    AND (CAST(? AS INTEGER) IS NULL OR participants_count > ?)
                )
                """, Boolean.class, roomId, Timestamp.from(clock.instant()), reducedCapacity, reducedCapacity);
        if (Boolean.TRUE.equals(blocked)) {
            throw new ApiException(HttpStatus.CONFLICT, "ROOM_HAS_BOOKINGS", reducedCapacity == null
                    ? "Нельзя отключить комнату с текущими или будущими встречами."
                    : "Для запланированных встреч требуется больше мест.");
        }
    }
}
