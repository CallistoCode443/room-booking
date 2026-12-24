package io.github.callistocode443.roombooking;

import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties = "auth.admin-email=chief@example.test")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({PostgresTestConfig.class, BookingIT.Time.class})
class AdministrationIT {
    private static final String USERS = "/api/v1/admin/users";
    private static final String BOOKINGS = "/api/v1/bookings";
    private static final String AUTH = "/api/v1/auth/";
    private static final String BLOCK = "{\"active\":false,\"confirmed\":true}";
    private static final String DEMOTE = "{\"role\":\"EMPLOYEE\"}";
    private static final String PROMOTE = "{\"role\":\"ADMIN\"}";
    private static final String VERSION = "{\"version\":0}";
    private static final String MEETING = """
            {"title":"План","description":"Детали","roomId":10,"version":0,
             "startAt":"2026-03-01T11:00:00+03:00","endAt":"2026-03-01T12:00:00+03:00"}
            """;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    private Cookie admin;
    private Cookie employee;
    private Cookie refresh;
    private long adminId;
    private long employeeId;
    private String target;

    @BeforeEach
    void prepare() throws Exception {
        db.execute("TRUNCATE bookings, refresh_sessions, rooms, room_equipment");
        db.update("UPDATE users SET is_active = TRUE, role = 'ADMIN' WHERE email = 'chief@example.test'");
        db.update("""
                INSERT INTO users (email, password_hash, first_name, last_name, role, created_at, updated_at)
                SELECT 'staff@example.test', password_hash, 'Иван', 'Иванов', 'EMPLOYEE', NOW(), NOW()
                FROM users WHERE email = 'chief@example.test'
                ON CONFLICT DO NOTHING
                """);
        db.update("UPDATE users SET is_active = TRUE, role = 'EMPLOYEE' WHERE email = 'staff@example.test'");
        db.update("""
                INSERT INTO rooms (id,name,capacity,floor,location,created_at,updated_at)
                VALUES (10,'Нева',8,2,'A',NOW(),NOW()), (11,'Дон',9,2,'B',NOW(),NOW())
                """);
        adminId = db.queryForObject("SELECT id FROM users WHERE role='ADMIN'", Long.class);
        employeeId = db.queryForObject("SELECT id FROM users WHERE role='EMPLOYEE'", Long.class);
        target = USERS + "/" + employeeId;
        admin = login("chief", 200).getCookie("access_token");
        var device = login("staff", 200);
        employee = device.getCookie("access_token");
        refresh = device.getCookie("refresh_token");
    }

    private MockHttpServletRequestBuilder write(MockHttpServletRequestBuilder request, String payload) throws Exception {
        var csrf = mvc.perform(get(AUTH + "csrf")).andReturn().getResponse();
        var body = json.readTree(csrf.getContentAsByteArray());
        return request.cookie(csrf.getCookie("XSRF-TOKEN")).header("X-XSRF-TOKEN", body.get("token").asString())
                .contentType(MediaType.APPLICATION_JSON).content(payload);
    }

    private MockHttpServletResponse login(String name, int expected) throws Exception {
        var response = mvc.perform(write(post(AUTH + "login"), """
                {"email":"%s@example.test","password":"example-admin-only"}
                """.formatted(name))).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(expected);
        return response;
    }

    private JsonNode expect(Cookie cookie, MockHttpServletRequestBuilder request, int expected) throws Exception {
        var result = mvc.perform(request.cookie(cookie)).andReturn();
        var response = result.getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(expected);
        return json.readTree(response.getContentAsByteArray());
    }

    @Test
    void directoryIsPagedAndRoleChangesApplyToCurrentAccess() throws Exception {
        var first = expect(admin, get(USERS + "?size=1"), 200);
        var second = expect(admin, get(USERS + "?size=1&page=1"), 200);
        assertThat(first.get("totalElements").asInt()).isEqualTo(2);
        assertThat(List.of(first, second)).extracting(p -> p.get("content").get(0).get("id").asLong())
                .containsExactlyInAnyOrder(adminId, employeeId);
        assertThat(expect(admin, get(target), 200).propertyNames())
                .containsExactlyInAnyOrder("id","email","firstName","lastName","role","active");
        expect(employee, get(USERS), 403);
        expect(employee, get(target), 403);
        expect(employee, write(patch(target + "/role"), PROMOTE), 403);
        expect(employee, write(patch(target + "/status"), BLOCK), 403);
        expect(employee, get(BOOKINGS), 403);
        expect(employee, get(BOOKINGS + "?organizerId=" + employeeId), 403);
        expect(admin, write(patch(target + "/role"), PROMOTE), 200);
        expect(employee, get(USERS), 200);
        expect(refresh, write(post(AUTH + "refresh"), ""), 401);
        expect(admin, write(patch(target + "/role"), DEMOTE), 200);
        expect(employee, get(USERS), 403);
    }

    private void currentMeeting() {
        db.update("""
                INSERT INTO bookings (id,room_id,organizer_id,title,start_at,end_at,created_at,updated_at)
                VALUES (900,10,?,'Сейчас','2026-03-01 10:00+03','2026-03-01 11:00+03',NOW(),NOW())
                """, employeeId);
    }

    @Test
    void blockRequiresConfirmationAndOnlyCancelsFutureMeetings() throws Exception {
        currentMeeting();
        var future = expect(employee, write(post(BOOKINGS), MEETING), 201);
        String path = BOOKINGS + "/" + future.get("id").asLong();
        var refusal = expect(admin, write(patch(target + "/status"), "{\"active\":false}"), 400);
        assertThat(refusal.get("code").asString()).isEqualTo("CONFIRMATION_REQUIRED");
        expect(employee, get(path), 200);
        expect(admin, write(patch(target + "/status"), BLOCK), 200);
        expect(employee, get(path), 401);
        expect(refresh, write(post(AUTH + "refresh"), ""), 401);
        login("staff", 401);
        assertThat(expect(admin, get(BOOKINGS + "/900"), 200).get("state").asString()).isEqualTo("IN_PROGRESS");
        var cancelled = expect(admin, get(path), 200);
        assertThat(cancelled.get("state").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("cancelledBy").asLong()).isEqualTo(adminId);
        assertThat(cancelled.get("version").asLong()).isOne();
        expect(admin, write(patch(target + "/status"), "{\"active\":true}"), 200);
        expect(employee, get(path), 401);
        var fresh = login("staff", 200).getCookie("access_token");
        assertThat(expect(fresh, get(path), 200).get("state").asString()).isEqualTo("CANCELLED");
    }

    @Test
    void failedCancellationRollsBackBlockAndSessionRevocation() throws Exception {
        expect(employee, write(post(BOOKINGS), MEETING), 201);
        db.execute("ALTER TABLE bookings ADD CONSTRAINT force_failure CHECK (status <> 'CANCELLED')");
        try {
            expect(admin, write(patch(target + "/status"), BLOCK), 500);
        } finally {
            db.execute("ALTER TABLE bookings DROP CONSTRAINT force_failure");
        }
        expect(employee, get(BOOKINGS + "/me"), 200);
        assertThat(db.queryForObject("SELECT is_active FROM users WHERE id=?", Boolean.class, employeeId)).isTrue();
        assertThat(db.queryForObject("SELECT revoked_at IS NULL FROM refresh_sessions WHERE user_id=?",
                Boolean.class, employeeId)).isTrue();
        assertThat(db.queryForObject("SELECT status FROM bookings", String.class)).isEqualTo("ACTIVE");
    }

    private List<Integer> race(Callable<Integer> a, Callable<Integer> b) throws Exception {
        var gate = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = List.of(a, b).stream().map(action -> pool.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return action.call();
            })).toList();
            return List.of(results.getFirst().get(15, TimeUnit.SECONDS), results.getLast().get(15, TimeUnit.SECONDS));
        }
    }

    @RepeatedTest(3)
    void concurrentDemotionAndBlockLeaveAnActiveAdministrator() throws Exception {
        var self = USERS + "/" + adminId;
        expect(admin, write(patch(self + "/role"), DEMOTE), 409);
        expect(admin, write(patch(self + "/status"), BLOCK), 409);
        expect(admin, write(patch(target + "/role"), PROMOTE), 200);
        var demote = write(patch(self + "/role"), DEMOTE).cookie(admin);
        var block = write(patch(target + "/status"), BLOCK).cookie(employee);
        assertThat(race(() -> mvc.perform(demote).andReturn().getResponse().getStatus(),
                () -> mvc.perform(block).andReturn().getResponse().getStatus())).containsExactlyInAnyOrder(200, 409);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM users WHERE is_active AND role='ADMIN'", Integer.class))
                .isOne();
    }

    @RepeatedTest(3)
    void blockingRacesWithCreationWithoutLeavingAnActiveBooking() throws Exception {
        var create = write(post(BOOKINGS), MEETING).cookie(employee);
        var block = write(patch(target + "/status"), BLOCK).cookie(admin);
        var result = race(() -> mvc.perform(create).andReturn().getResponse().getStatus(),
                () -> mvc.perform(block).andReturn().getResponse().getStatus());
        assertThat(result.getFirst()).isIn(201, 401, 403);
        assertThat(result.getLast()).isEqualTo(200);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM bookings WHERE status='ACTIVE'", Integer.class)).isZero();
    }

    @Test
    void adminCanFilterAndManageOtherMeetingsWithoutTakingOwnership() throws Exception {
        currentMeeting();
        var event = expect(employee, write(post(BOOKINGS), MEETING), 201);
        expect(admin, write(post(BOOKINGS), MEETING.replace(":10,", ":11,")), 201);
        var all = expect(admin, get(BOOKINGS + "?size=1&page=1"), 200);
        assertThat(all.get("totalElements").asInt()).isEqualTo(3);
        var filtered = expect(admin, get(BOOKINGS + "?state=SCHEDULED&roomId=10&organizerId=" + employeeId), 200);
        assertThat(filtered.get("totalElements").asInt()).isOne();
        assertThat(filtered.get("content").get(0)).isEqualTo(event);
        var path = BOOKINGS + "/" + event.get("id").asLong();
        var edited = expect(admin, write(put(path), MEETING.replace("План","Обновлено")), 200);
        assertThat(edited.get("organizerId").asLong()).isEqualTo(employeeId);
        expect(admin, write(post(path + "/cancel"), "{\"version\":1}"), 200);
        var done = expect(admin, write(post(BOOKINGS + "/900/finish"), VERSION), 200);
        assertThat(done.get("state").asString()).isEqualTo("FINISHED_EARLY");
        assertThat(done.get("organizerId").asLong()).isEqualTo(employeeId);
        expect(admin, write(put(BOOKINGS + "/900"), MEETING.replace("\"version\":0", "\"version\":1")), 409);
    }
}
