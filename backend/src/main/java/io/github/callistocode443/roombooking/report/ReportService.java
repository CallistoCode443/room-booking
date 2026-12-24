package io.github.callistocode443.roombooking.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ReportService {
    private final JdbcClient jdbc;

    record RoomUsage(long roomId, String roomName, long bookingCount, long durationSeconds) {}
    record Utilization(long roomId, String roomName, long workingSeconds, BigDecimal percent) {}
    record Cancellations(long count) {}
    record Activity(long organizerId, String organizerName, long bookingCount) {}

    private JdbcClient.StatementSpec query(String sql, ReportPeriod period) {
        return jdbc.sql(sql).param("start", Timestamp.from(period.start())).param("end", Timestamp.from(period.end()));
    }

    List<RoomUsage> rooms(ReportPeriod period) {
        return query("""
                SELECT r.id AS room_id, r.name AS room_name,
                       COUNT(b.id) FILTER (WHERE b.start_at >= :start) AS booking_count,
                       COALESCE(SUM(EXTRACT(EPOCH FROM (
                           LEAST(COALESCE(b.finished_at, b.end_at), :end) - GREATEST(b.start_at, :start)
                       ))) FILTER (WHERE b.id IS NOT NULL), 0)::BIGINT AS duration_seconds
                FROM rooms r
                LEFT JOIN bookings b ON b.room_id = r.id AND b.status = 'ACTIVE'
                    AND b.start_at < :end AND COALESCE(b.finished_at, b.end_at) >= :start
                GROUP BY r.id ORDER BY r.name, r.id
                """, period).query(RoomUsage.class).list();
    }

    List<Utilization> utilization(ReportPeriod period) {
        return rooms(period).stream().map(room -> {
            var percent = BigDecimal.valueOf(room.durationSeconds()).movePointRight(2)
                    .divide(BigDecimal.valueOf(period.workingSeconds()), 2, RoundingMode.HALF_UP);
            return new Utilization(room.roomId(), room.roomName(), period.workingSeconds(), percent);
        }).toList();
    }

    Cancellations cancellations(ReportPeriod period) {
        return new Cancellations(query("""
                SELECT COUNT(*) FROM bookings
                WHERE status = 'CANCELLED' AND cancelled_at >= :start AND cancelled_at < :end
                """, period).query(Long.class).single());
    }

    List<Activity> users(ReportPeriod period) {
        return query("""
                SELECT u.id AS organizer_id, CONCAT(u.first_name, ' ', u.last_name) AS organizer_name,
                       COUNT(*) AS booking_count
                FROM bookings b JOIN users u ON u.id = b.organizer_id
                WHERE b.status = 'ACTIVE' AND b.start_at >= :start AND b.start_at < :end
                GROUP BY u.id ORDER BY booking_count DESC, u.id
                """, period).query(Activity.class).list();
    }
}
