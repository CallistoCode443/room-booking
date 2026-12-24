package io.github.callistocode443.roombooking;

import io.github.callistocode443.roombooking.security.TokenService;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({PostgresTestConfig.class, BookingIT.Time.class})
class ReportIT {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired TokenService tokens;
    private Cookie owner;
    private Cookie admin;

    @BeforeEach
    void prepare() {
        db.execute("TRUNCATE bookings, room_equipment, rooms");
        db.update("""
                INSERT INTO rooms (id,name,capacity,floor,location,created_at,updated_at)
                SELECT n, 'Room ' || n, 10, 2, 'A', NOW(), NOW() FROM generate_series(10,12) n
                """);
        db.update("""
                INSERT INTO users (id,email,password_hash,first_name,last_name,role,created_at,updated_at)
                SELECT n, n || '@example.test', '-', 'Иван', 'Иванов', 'EMPLOYEE', NOW(), NOW()
                FROM generate_series(20,21) n ON CONFLICT DO NOTHING
                """);
        owner = cookie(20);
        admin = cookie(db.queryForObject("SELECT id FROM users WHERE role = 'ADMIN'", Long.class));
    }

    private Cookie cookie(long id) {
        UUID session = UUID.randomUUID();
        db.update("""
                INSERT INTO refresh_sessions (id, user_id, token_hash, created_at, expires_at)
                VALUES (?, ?, ?, NOW(), NOW() + INTERVAL '7 days')
                """, session, id, session.toString());
        return new Cookie("access_token", tokens.issue(id, session).access());
    }

    private static final String API = "/api/v1/reports/";
    private static final String DAY = "?from=2026-03-01&to=2026-03-01";

    private JsonNode report(String path) throws Exception {
        var response = mvc.perform(get(API + path).cookie(admin)).andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json.readTree(response.getContentAsByteArray());
    }

    private void seed() {
        db.update("""
                INSERT INTO bookings (room_id, organizer_id, title, start_at, end_at, finished_at, created_at, updated_at)
                VALUES (10,20,'Утро','2026-03-01 08:00+03','2026-03-01 10:00+03',NULL,NOW(),NOW()),
                       (10,20,'День','2026-03-01 10:00+03','2026-03-01 15:00+03',NULL,NOW(),NOW()),
                       (11,21,'Итоги','2026-03-01 09:00+03','2026-03-01 12:00+03','2026-03-01 10:47+03',NOW(),NOW()),
                       (11,21,'Завтра','2026-03-02 08:00+03','2026-03-02 09:00+03',NULL,NOW(),NOW())
                """);
        db.update("""
                INSERT INTO bookings (room_id, organizer_id, title, start_at, end_at, status, cancelled_by,
                                      cancelled_at, created_at, updated_at)
                VALUES (10,20,'А','2026-03-01 11:00+03','2026-03-01 12:00+03','CANCELLED',20,
                        '2026-02-28 23:59+03',NOW(),NOW()),
                       (10,20,'Б','2026-03-03 11:00+03','2026-03-03 12:00+03','CANCELLED',20,
                        '2026-03-01 00:00+03',NOW(),NOW()),
                       (10,20,'В','2026-03-04 11:00+03','2026-03-04 12:00+03','CANCELLED',20,
                        '2026-03-01 23:59+03',NOW(),NOW())
                """);
    }

    @Test
    void allReportsRequireAdministratorAndValidDates() throws Exception {
        for (String path : List.of("rooms", "utilization", "bookings", "cancellations", "users")) {
            assertThat(mvc.perform(get(API + path + DAY).cookie(owner)).andReturn().getResponse().getStatus())
                    .isEqualTo(403);
            for (String invalid : List.of("?from=2026-03-02&to=2026-03-01", "?from=2026-03-01",
                    "?from=2026-02-30&to=2026-03-01")) {
                assertThat(mvc.perform(get(API + path + invalid).cookie(admin)).andReturn().getResponse().getStatus())
                        .as(path + invalid).isEqualTo(400);
            }
        }
    }

    @Test
    void pagesIncludeCancelledMeetingsAndUseActualStates() throws Exception {
        seed();
        var first = report("bookings" + DAY + "&size=2");
        assertThat(first.get("totalElements").asInt()).isEqualTo(4);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(first.get("content").get(0).get("state").asString()).isEqualTo("COMPLETED");
        assertThat(first.get("content").get(1).get("state").asString()).isEqualTo("FINISHED_EARLY");
        var second = report("bookings" + DAY + "&page=1&size=2").get("content");
        assertThat(second.get(0).get("state").asString()).isEqualTo("IN_PROGRESS");
        assertThat(second.get(1).get("state").asString()).isEqualTo("CANCELLED");
    }

    @Test
    void occupancyUsesEffectiveDurationAndCountsAllDays() throws Exception {
        seed();
        var rooms = report("rooms" + DAY);
        assertThat(rooms.get(0).get("bookingCount").asInt()).isEqualTo(2);
        assertThat(rooms.get(0).get("durationSeconds").asLong()).isEqualTo(7 * 3600);
        assertThat(rooms.get(1).get("bookingCount").asInt()).isEqualTo(1);
        assertThat(rooms.get(1).get("durationSeconds").asLong()).isEqualTo(107 * 60);
        var usage = report("utilization" + DAY);
        assertThat(usage.get(0).get("percent").asDouble()).isEqualTo(50);
        assertThat(usage.get(1).get("percent").asDouble()).isEqualTo(12.74);
        assertThat(usage.get(2).get("percent").asDouble()).isZero();
        assertThat(report("utilization?from=2026-03-01&to=2026-03-02").get(0).get("percent").asDouble())
                .isEqualTo(25);
    }

    @Test
    void durationsAreClippedAtBothMoscowMidnights() throws Exception {
        db.update("""
                INSERT INTO bookings (room_id, organizer_id, title, start_at, end_at, created_at, updated_at)
                VALUES (10,20,'А','2026-02-28 23:00+03','2026-03-01 00:15+03',NOW(),NOW()),
                       (10,20,'Б','2026-03-01 23:30+03','2026-03-02 01:00+03',NOW(),NOW())
                """);
        var room = report("rooms" + DAY).get(0);
        assertThat(room.get("durationSeconds").asLong()).isEqualTo(45 * 60);
        assertThat(room.get("bookingCount").asInt()).isEqualTo(1);
    }

    @Test
    void cancellationsUseEventDateAndOrganizersAreGroupedById() throws Exception {
        seed();
        assertThat(report("cancellations" + DAY).get("count").asInt()).isEqualTo(2);
        var users = report("users" + DAY);
        assertThat(users.size()).isEqualTo(2);
        assertThat(users.get(0).get("organizerName")).isEqualTo(users.get(1).get("organizerName"));
        assertThat(users.get(0).get("organizerId").asInt()).isEqualTo(20);
        assertThat(users.get(1).get("organizerId").asInt()).isEqualTo(21);
        assertThat(users.get(0).get("bookingCount").asInt()).isEqualTo(2);
        assertThat(users.get(1).get("bookingCount").asInt()).isEqualTo(1);
    }

    @Test
    void emptyPeriodRetainsRoomsWithZeroUsage() throws Exception {
        assertThat(report("bookings" + DAY).get("totalElements").asInt()).isZero();
        assertThat(report("users" + DAY).size()).isZero();
        assertThat(report("cancellations" + DAY).get("count").asInt()).isZero();
        assertThat(report("rooms" + DAY).get(0).get("durationSeconds").asLong()).isZero();
        assertThat(report("utilization" + DAY).get(0).get("percent").asDouble()).isZero();
    }
}
