package io.github.callistocode443.roombooking;

import io.github.callistocode443.roombooking.security.TokenService;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({PostgresTestConfig.class, BookingIT.Time.class})
class BookingIT {
    @TestConfiguration
    static class Time {
        @Bean
        @Primary
        Clock fixed() {
            return Clock.fixed(Instant.parse("2026-03-01T10:47:00+03:00"), ZoneId.of("Europe/Moscow"));
        }
    }

    private static final String API = "/api/v1/bookings";
    private static final String ROOM = "/api/v1/rooms/10";
    private static final String VERSION = "{\"version\":0}";
    private static final String DISABLE = "{\"version\":0,\"active\":false}";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired TokenService tokens;
    @Autowired TransactionTemplate transactions;
    private Cookie owner;
    private Cookie colleague;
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
        colleague = cookie(21);
        admin = cookie(db.queryForObject("SELECT id FROM users WHERE role = 'ADMIN'", Long.class));
    }

    private Cookie cookie(long id) {
        return new Cookie("access_token", tokens.issue(id, UUID.randomUUID()).access());
    }

    private String data(int room, String start, String end) {
        return """
                {"roomId":%d,"title":"План","description":"Детали","participantsCount":8,
                 "startAt":"2026-03-01T%s:00+03:00","endAt":"2026-03-01T%s:00+03:00","version":0}
                """.formatted(room, start, end);
    }

    private String slot(int room) {
        return data(room, "11:00", "12:00");
    }

    private record Result(int status, JsonNode body) {}

    private Result send(Cookie actor, MockHttpServletRequestBuilder request, String payload) throws Exception {
        if (payload != null) {
            var csrf = mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
            var token = json.readTree(csrf.getContentAsByteArray());
            request.cookie(csrf.getCookie("XSRF-TOKEN")).header("X-XSRF-TOKEN", token.get("token").asString())
                    .contentType(MediaType.APPLICATION_JSON).content(payload);
        }
        var result = mvc.perform(request.cookie(actor)).andReturn();
        var response = result.getResponse();
        if (response.getStatus() >= 500) {
            throw new AssertionError("Unexpected server error", result.getResolvedException());
        }
        return new Result(response.getStatus(), json.readTree(response.getContentAsByteArray()));
    }

    private JsonNode expect(Cookie actor, MockHttpServletRequestBuilder request, String payload, int status)
            throws Exception {
        var result = send(actor, request, payload);
        assertThat(result.status()).as(result.body().toString()).isEqualTo(status);
        return result.body();
    }

    @Test
    void databaseEnforcesRangesAndReferences() {
        assertThat(db.queryForObject("SELECT COUNT(*) FROM pg_extension WHERE extname='btree_gist'", Integer.class))
                .isOne();
        String insert = """
                INSERT INTO bookings (room_id, organizer_id, title, start_at, end_at, created_at, updated_at)
                VALUES (?,20,'Test',NOW(),NOW()+CAST(? AS INTERVAL),NOW(),NOW())
                """;
        assertThatThrownBy(() -> db.update(insert, 10, "-1 hour")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> db.update(insert, 99, "1 hour")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void validatesParticipantsAndPeriodAndAllowsAdjacentSlots() throws Exception {
        for (String value : List.of("0", "-1", "1.5")) {
            expect(owner, post(API), slot(10).replace(":8,", ":" + value + ","), 400);
        }
        expect(owner, post(API), data(10, "10:45", "11:00"), 422);
        expect(owner, post(API), slot(10).replace(":8,", ":12,"), 201);
        var next = data(10, "12:00", "13:00").replace("\"participantsCount\":8,", "");
        expect(owner, post(API), next, 201);
        assertThat(expect(colleague, post(API), data(10, "11:15", "11:45"), 409).get("code").asString())
                .isEqualTo("ROOM_ALREADY_BOOKED");
        assertThat(expect(owner, post(API), slot(11), 409).get("code").asString())
                .isEqualTo("ORGANIZER_ALREADY_BOOKED");
    }

    @Test
    void viewsAndVersionsRespectOwnerAndAdmin() throws Exception {
        var created = expect(owner, post(API), slot(10), 201);
        String path = API + "/" + created.get("id").asLong();
        assertThat(created.get("organizerId").asLong()).isEqualTo(20);
        var limited = expect(colleague, get(path), null, 200);
        assertThat(limited.propertyNames()).containsExactlyInAnyOrder("id","roomId","roomName","title",
                "organizerName","startAt","endAt");
        expect(colleague, put(path), slot(11), 403);
        expect(colleague, post(path + "/cancel"), VERSION, 403);
        assertThat(expect(admin, get(path), null, 200)).isEqualTo(created);
        expect(colleague, post(API), slot(11), 201);
        expect(owner, put(path), slot(11), 409);
        var edited = expect(admin, put(path), slot(10).replace("План","Новый план"), 200);
        assertThat(edited.get("organizerId").asLong()).isEqualTo(20);
        assertThat(expect(owner, put(path), slot(12), 409).get("code").asString())
                .isEqualTo("OPTIMISTIC_LOCK_CONFLICT");
        var later = expect(owner, post(API), data(11, "13:00", "14:00"), 201);
        for (int page = 0; page < 2; page++) {
            var result = expect(owner, get(API + "/me?size=1&page=" + page), null, 200);
            assertThat(result.get("totalElements").asLong()).isEqualTo(2);
            var row = result.get("content").get(0);
            assertThat(row.get("organizerId").asLong()).isEqualTo(20);
            assertThat(row.get("id")).isEqualTo((page == 0 ? later : created).get("id"));
        }
    }

    @Test
    void cancellationFreesSlotAndProtectsRoomUntilThen() throws Exception {
        var path = API + "/" + expect(owner, post(API), slot(10), 201).get("id").asLong();
        expect(admin, patch(ROOM + "/status"), DISABLE, 409);
        String room = """
                {"name":"North","location":"A","floor":2,"capacity":5,"version":0}
                """;
        expect(admin, put(ROOM), room, 409);
        expect(admin, put(ROOM), room.replace(":5", ":8"), 200);
        expect(owner, post(path + "/finish"), VERSION, 409);
        expect(admin, post(path + "/cancel"), VERSION, 200);
        var cancelled = expect(owner, get(path), null, 200);
        assertThat(cancelled.get("state").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("cancelledBy").asLong()).isEqualTo(tokens.accessUser(admin.getValue()));
        expect(colleague, post(API), slot(10), 201);
        var other = expect(owner, post(API), data(11, "13:00", "14:00"), 201);
        expect(owner, post(API + "/" + other.get("id").asLong() + "/cancel"), VERSION, 200);
        expect(admin, patch("/api/v1/rooms/11/status"), DISABLE, 200);
        expect(owner, post(API), slot(11), 409);
    }

    @Test
    void earlyFinishPreservesPlanAndReleasesRemainingTime() throws Exception {
        db.update("""
                INSERT INTO bookings (id,room_id,organizer_id,title,start_at,end_at,created_at,updated_at)
                VALUES (900,10,20,'Test','2026-03-01 10:00+03','2026-03-01 12:00+03',NOW(),NOW())
                """);
        expect(admin, patch(ROOM + "/status"), DISABLE, 409);
        expect(owner, post(API + "/900/cancel"), VERSION, 409);
        expect(owner, post(API + "/900/finish"), VERSION, 200);
        var finished = expect(owner, get(API + "/900"), null, 200);
        assertThat(finished.get("state").asString()).isEqualTo("FINISHED_EARLY");
        assertThat(finished.get("finishedAt").asString()).isEqualTo("2026-03-01T07:47:00Z");
        assertThat(finished.get("endAt").asString()).isEqualTo("2026-03-01T09:00:00Z");
        var next = expect(owner, post(API), slot(10), 201);
        expect(owner, post(API + "/" + next.get("id").asLong() + "/cancel"), VERSION, 200);
        expect(admin, patch(ROOM + "/status"), DISABLE, 200);
    }

    @Test
    void completedMeetingDoesNotBlockDisablingRoom() throws Exception {
        db.update("""
                INSERT INTO bookings (room_id,organizer_id,title,start_at,end_at,created_at,updated_at)
                VALUES (10,20,'Test','2026-03-01 09:00+03','2026-03-01 10:00+03',NOW(),NOW())
                """);
        expect(admin, patch(ROOM + "/status"), DISABLE, 200);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class)).isOne();
    }

    private void race(Callable<Result> first, Callable<Result> second, int success) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futures = List.of(first, second).stream().map(action -> pool.submit(() ->
                    transactions.execute(tx -> {
                        try {
                            db.execute("SET LOCAL lock_timeout = '5s'");
                            barrier.await(10, TimeUnit.SECONDS);
                            int status = action.call().status();
                            if (status >= 400) tx.setRollbackOnly();
                            return status;
                        } catch (Exception e) {
                            throw new AssertionError(e);
                        }
                    }))).toList();
            assertThat(List.of(futures.getFirst().get(15, TimeUnit.SECONDS),
                    futures.getLast().get(15, TimeUnit.SECONDS))).containsExactlyInAnyOrder(success, 409);
        }
    }

    @Test
    void concurrentCreateMoveAndDisablePreserveInvariants() throws Exception {
        race(() -> send(owner, post(API), slot(10)), () -> send(colleague, post(API), slot(10)), 201);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class)).isOne();
        db.execute("TRUNCATE bookings");
        race(() -> send(owner, post(API), slot(10)), () -> send(owner, post(API), slot(11)), 201);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class)).isOne();
        db.execute("TRUNCATE bookings");
        var a = expect(owner, post(API), slot(10), 201).get("id").asLong();
        var b = expect(colleague, post(API), slot(11), 201).get("id").asLong();
        race(() -> send(owner, put(API + "/" + a), slot(12)),
                () -> send(colleague, put(API + "/" + b), slot(12)), 200);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings WHERE room_id=12", Integer.class)).isOne();
        db.execute("TRUNCATE bookings");
        race(() -> {
            var r = send(owner, post(API), slot(10));
            return new Result(r.status() == 201 ? 200 : r.status(), r.body());
        }, () -> send(admin, patch(ROOM + "/status"), DISABLE), 200);
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM bookings b JOIN rooms r ON r.id=b.room_id WHERE NOT r.is_active
                """, Integer.class)).isZero();
    }
}
