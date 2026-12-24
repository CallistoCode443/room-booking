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
import org.junit.jupiter.api.RepeatedTest;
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
        UUID session = UUID.randomUUID();
        db.update("""
                INSERT INTO refresh_sessions (id, user_id, token_hash, created_at, expires_at)
                VALUES (?, ?, ?, NOW(), NOW() + INTERVAL '7 days')
                """, session, id, session.toString());
        return new Cookie("access_token", tokens.issue(id, session).access());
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
    void errorResponsesFollowProblemContract() throws Exception {
        ProblemAssertions.assertProblem(mvc.perform(get(API + "/me").cookie(owner).param("size", "private-data")),
                400, "VALIDATION_ERROR", API + "/me");
        ProblemAssertions.assertProblem(mvc.perform(get(API + "/me")), 401, "AUTHENTICATION_REQUIRED", API + "/me");
        ProblemAssertions.assertProblem(mvc.perform(get(API).cookie(owner)), 403, "ACCESS_DENIED", API);
        ProblemAssertions.assertProblem(mvc.perform(get(API + "/0").cookie(owner)), 404, "BOOKING_NOT_FOUND", API + "/0");
        var csrf = mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
        var token = json.readTree(csrf.getContentAsByteArray()).get("token").asString();
        expect(owner, post(API), slot(10), 201);
        for (boolean invalid : List.of(false, true)) {
            var payload = invalid ? data(10, "11:01", "12:00") : slot(10);
            var result = mvc.perform(post(API).cookie(owner, csrf.getCookie("XSRF-TOKEN"))
                    .header("X-XSRF-TOKEN", token).contentType(MediaType.APPLICATION_JSON)
                    .content(payload.replace("План", "private-data")));
            ProblemAssertions.assertProblem(result, invalid ? 422 : 409,
                    invalid ? "INVALID_BOOKING_PERIOD" : "ROOM_ALREADY_BOOKED", API);
        }
    }

    @Test
    void searchDoesNotReserveSlotAndMoveRechecksOrganizer() throws Exception {
        assertThat(expect(owner, search("11:00", "12:00"), null, 200).size()).isEqualTo(3);
        expect(colleague, post(API), slot(10), 201);
        expect(owner, post(API), slot(10), 409);
        expect(owner, post(API), slot(11), 201);
        var later = expect(owner, post(API), data(12, "13:00", "14:00"), 201);
        var path = API + "/" + later.get("id").asLong();
        assertThat(expect(owner, put(path), slot(12), 409).get("code").asString())
                .isEqualTo("ORGANIZER_ALREADY_BOOKED");
        assertThat(expect(owner, get(path), null, 200)).isEqualTo(later);
    }

    @RepeatedTest(3)
    void concurrentEditsOnlyApplyOneVersion() throws Exception {
        var path = API + "/" + expect(owner, post(API), slot(10), 201).get("id").asLong();
        race(() -> send(owner, put(path), slot(11)), () -> send(owner, put(path), slot(12)), 200);
        assertThat(db.queryForObject("SELECT version FROM bookings", Long.class)).isOne();
        assertThat(db.queryForObject("SELECT room_id FROM bookings", Long.class)).isIn(11L, 12L);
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

    @RepeatedTest(3)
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

    private static final String DAY = "/api/v1/calendar?date=2026-03-01";

    private MockHttpServletRequestBuilder search(String start, String end) {
        return get("/api/v1/rooms/available")
                .param("startAt", "2026-03-01T" + start + ":00+03:00")
                .param("endAt", "2026-03-01T" + end + ":00+03:00");
    }

    @Test
    void searchRequiresAllEquipmentAndInclusiveCapacity() throws Exception {
        db.update("UPDATE rooms SET capacity = id - 3");
        db.update("INSERT INTO equipment (id, name) VALUES (1,'Экран'),(2,'Доска')");
        db.update("INSERT INTO room_equipment VALUES (10,1),(10,2),(11,1),(11,2),(12,1)");
        var minimum = search("11:00", "12:00").param("minCapacity", "8");
        var results = expect(owner, minimum, null, 200);
        assertThat(results.size()).isEqualTo(2);
        assertThat(results.get(0).get("capacity").asInt()).isEqualTo(8);
        assertThat(results.get(1).get("capacity").asInt()).isEqualTo(9);
        var both = expect(owner, minimum.param("equipmentIds", "1", "2"), null, 200);
        assertThat(both.size()).isOne();
        assertThat(both.get(0).get("id").asLong()).isEqualTo(11);
        expect(admin, patch("/api/v1/rooms/11/status"), DISABLE, 200);
        assertThat(expect(owner, minimum, null, 200).size()).isZero();
        assertThat(expect(owner, get(DAY), null, 200).get("rooms").size()).isEqualTo(2);
        expect(owner, search("11:10", "12:00"), null, 422);
        expect(owner, search("11:00", "12:00").param("minCapacity", "0"), null, 400);
    }

    @Test
    void calendarLimitsFieldsAndMatchesAvailabilityAfterCancellation() throws Exception {
        var created = expect(owner, post(API), slot(10), 201);
        expect(owner, post(API), slot(11).replace("03-01", "03-02"), 201);
        var day = expect(colleague, get(DAY), null, 200);
        assertThat(day.get("date").asString()).isEqualTo("2026-03-01");
        assertThat(day.get("bookings").size()).isOne();
        assertThat(day.get("bookings").get(0).propertyNames()).containsExactlyInAnyOrder(
                "id", "roomId", "roomName", "title", "organizerName", "startAt", "endAt");
        var tomorrow = expect(colleague, get(DAY.replace("03-01", "03-02")), null, 200);
        assertThat(tomorrow.get("bookings").get(0).get("roomId").asLong()).isEqualTo(11);
        assertThat(expect(owner, get(DAY), null, 200).get("bookings").get(0)).isEqualTo(created);
        assertThat(expect(admin, get(DAY), null, 200).get("bookings").get(0)).isEqualTo(created);
        assertThat(expect(colleague, search("11:45", "12:15"), null, 200).size()).isEqualTo(2);
        assertThat(expect(colleague, search("12:00", "12:15"), null, 200).size()).isEqualTo(3);
        expect(owner, post(API + "/" + created.get("id").asLong() + "/cancel"), VERSION, 200);
        assertThat(expect(colleague, get(DAY), null, 200).get("bookings").size()).isZero();
        assertThat(expect(colleague, search("11:00", "12:00"), null, 200).size()).isEqualTo(3);
    }

    @Test
    void earlyFinishShortensCalendarAndReleasesRoomForSearch() throws Exception {
        db.update("""
                INSERT INTO bookings (id,room_id,organizer_id,title,start_at,end_at,created_at,updated_at)
                VALUES (901,10,20,'Test','2026-03-01 10:00+03','2026-03-01 12:00+03',NOW(),NOW())
                """);
        assertThat(expect(colleague, search("11:00", "12:00"), null, 200).size()).isEqualTo(2);
        expect(owner, post(API + "/901/finish"), VERSION, 200);
        var meeting = expect(colleague, get(DAY), null, 200).get("bookings").get(0);
        assertThat(meeting.get("endAt").asString()).isEqualTo("2026-03-01T07:47:00Z");
        assertThat(expect(colleague, search("11:00", "12:00"), null, 200).size()).isEqualTo(3);
    }

    @Test
    void queryCountDoesNotGrowWithCatalog(@Autowired jakarta.persistence.EntityManagerFactory factory)
            throws Exception {
        var stats = factory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        try {
            db.update("DELETE FROM rooms WHERE id <> 10");
            expect(owner, post(API), slot(10), 201);
            stats.clear();
            expect(owner, get(DAY), null, 200);
            long calendarQueries = stats.getPrepareStatementCount();
            expect(owner, search("12:00", "13:00"), null, 200);
            long searchQueries = stats.getPrepareStatementCount() - calendarQueries;
            assertThat(calendarQueries).isEqualTo(3);
            assertThat(searchQueries).isEqualTo(3);
            db.update("""
                    INSERT INTO rooms (id,name,capacity,floor,location,created_at,updated_at)
                    SELECT n, 'Room ' || n, 8, 1, 'A', NOW(), NOW() FROM generate_series(11,59) n
                    """);
            db.update("""
                    INSERT INTO bookings (room_id,organizer_id,title,start_at,end_at,created_at,updated_at)
                    SELECT n,21,'Test','2026-03-01 08:00+03'::TIMESTAMPTZ + (n-11)*INTERVAL '15 minutes',
                        '2026-03-01 08:15+03'::TIMESTAMPTZ + (n-11)*INTERVAL '15 minutes', NOW(), NOW()
                    FROM generate_series(11,59) n
                    """);
            stats.clear();
            var day = expect(owner, get(DAY), null, 200);
            assertThat(day.get("rooms").size()).isEqualTo(50);
            assertThat(day.get("bookings").size()).isEqualTo(50);
            assertThat(stats.getPrepareStatementCount()).isEqualTo(calendarQueries);
            expect(owner, search("12:00", "13:00"), null, 200);
            assertThat(stats.getPrepareStatementCount()).isEqualTo(calendarQueries + searchQueries);
        } finally {
            stats.setStatisticsEnabled(false);
        }
    }

    @Test
    void filtersOwnBookingsByComputedStateBeforePagination() throws Exception {
        db.update("""
                INSERT INTO bookings (room_id, organizer_id, title, start_at, end_at, finished_at, created_at, updated_at)
                VALUES (10,20,'Past','2026-03-01 08:00+03','2026-03-01 09:00+03',NULL,NOW(),NOW()),
                       (10,20,'Short','2026-03-01 09:00+03','2026-03-01 10:00+03','2026-03-01 09:30+03',NOW(),NOW()),
                       (10,20,'Now','2026-03-01 10:00+03','2026-03-01 11:00+03',NULL,NOW(),NOW())
                """);
        var cancelled = expect(owner, post(API), slot(10), 201);
        expect(owner, post(API + "/" + cancelled.get("id").asLong() + "/cancel"), VERSION, 200);
        expect(owner, post(API), slot(10), 201);
        expect(colleague, post(API), slot(11), 201);
        for (String state : List.of("SCHEDULED", "IN_PROGRESS", "COMPLETED", "FINISHED_EARLY", "CANCELLED")) {
            var result = expect(owner, get(API + "/me?size=1&state=" + state), null, 200);
            assertThat(result.get("totalElements").asLong()).isOne();
            assertThat(result.get("content").get(0).get("state").asString()).isEqualTo(state);
            assertThat(result.get("content").get(0).get("organizerId").asLong()).isEqualTo(20);
        }
        expect(owner, get(API + "/me?state=UNKNOWN"), null, 400);
    }
}
