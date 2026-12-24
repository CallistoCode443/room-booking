package io.github.callistocode443.roombooking;

import io.github.callistocode443.roombooking.demo.DemoInitializer;
import io.github.callistocode443.roombooking.user.Role;
import io.github.callistocode443.roombooking.user.UserService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "DEMO_PASSWORD=demo-only-for-tests")
@ActiveProfiles({"test", "demo"})
@Import({PostgresTestConfig.class, BookingIT.Time.class})
class DemoIT {
    @Test
    void demoUsesOfficeTimeAndPreservesChangesOnRestart(@Autowired DemoInitializer demo,
            @Autowired UserService users, @Autowired JdbcTemplate db, @Autowired Clock clock) {
        assertThat(users.authenticate("admin@example.test", "example-admin-only").orElseThrow().role())
                .isEqualTo(Role.ADMIN);
        assertThat(users.authenticate("anna@example.test", "demo-only-for-tests").orElseThrow().role())
                .isEqualTo(Role.EMPLOYEE);
        var now = Timestamp.from(clock.instant());
        assertThat(db.queryForObject("""
                SELECT title FROM bookings WHERE status = 'ACTIVE'
                  AND start_at <= ? AND COALESCE(finished_at, end_at) > ?
                """, String.class, now, now)).isEqualTo("Обзор прототипа");
        var day = LocalDate.now(clock).atStartOfDay(clock.getZone());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings WHERE start_at < ?",
                Integer.class, Timestamp.from(day.toInstant()))).isEqualTo(4);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings WHERE start_at >= ?",
                Integer.class, Timestamp.from(day.plusDays(1).toInstant()))).isEqualTo(2);
        db.update("UPDATE rooms SET name = 'Ладога' WHERE name = 'Ока'");
        demo.run(null);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM rooms", Integer.class)).isEqualTo(4);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM rooms WHERE name='Ладога'", Integer.class)).isOne();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(3);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM equipment", Integer.class)).isEqualTo(4);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class)).isEqualTo(13);
    }
}
