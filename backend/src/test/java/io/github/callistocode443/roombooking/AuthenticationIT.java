package io.github.callistocode443.roombooking;

import io.github.callistocode443.roombooking.user.UserService;
import jakarta.servlet.http.Cookie;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({PostgresTestConfig.class, AuthenticationIT.AdminProbe.class})
class AuthenticationIT {
    private static final String AUTH = "/api/v1/auth/";
    private static final String ME = "/api/v1/users/me";
    private static final String ADMIN = "/api/v1/admin/probe";
    private static final String PASSWORD = "example-test-password";
    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper json;

    @RestController
    static class AdminProbe {
        @GetMapping(ADMIN)
        String check() {
            return "OK";
        }
    }

    private MockHttpServletRequestBuilder request(String action) throws Exception {
        return csrf(post(AUTH + action));
    }

    private MockHttpServletRequestBuilder csrf(MockHttpServletRequestBuilder request) throws Exception {
        var csrf = mvc.perform(get(AUTH + "csrf")).andExpect(status().isOk()).andReturn().getResponse();
        var body = json.readTree(csrf.getContentAsByteArray());
        return request.cookie(csrf.getCookie("XSRF-TOKEN"))
                .header(body.get("headerName").asString(), body.get("token").asString())
                .contentType(MediaType.APPLICATION_JSON);
    }

    private MockHttpServletRequestBuilder registration(String email) throws Exception {
        return request("register").content("""
                {"firstName":"Иван","lastName":"Иванов","email":"%s","password":"%s","role":"ADMIN"}
                """.formatted(email, PASSWORD));
    }

    private MockHttpServletRequestBuilder credentials(String email, String password) throws Exception {
        return request("login").content("""
                {"email":"%s","password":"%s"}
                """.formatted(email, password));
    }

    private MockHttpServletResponse login(String email) throws Exception {
        mvc.perform(registration(email)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("EMPLOYEE"));
        return mvc.perform(credentials(email, PASSWORD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordHash").doesNotExist()).andReturn().getResponse();
    }

    @Test
    void requiresCsrfAndUsesProblemDetails() throws Exception {
        for (String action : new String[]{"register", "login", "refresh", "logout"}) {
            mvc.perform(post(AUTH + action)).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        }
        mvc.perform(get(ME)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        mvc.perform(get(ME).cookie(new Cookie("access_token", "broken"))).andExpect(status().isUnauthorized());
    }

    @Test
    void registrationNormalizesEmailAndStoresOnlyBcrypt(@Autowired PasswordEncoder passwords) throws Exception {
        String email = "person@example.test";
        mvc.perform(registration("PERSON@example.test")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"));
        mvc.perform(registration(email)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
        var hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, email);
        assertThat(hash).isNotEqualTo(PASSWORD);
        assertThat(passwords.matches(PASSWORD, hash)).isTrue();
        mvc.perform(credentials(email, "incorrect")).andExpect(status().isUnauthorized());
        mvc.perform(credentials(email, PASSWORD)).andExpect(status().isOk());
    }

    @Test
    void completeSessionLifecycle() throws Exception {
        var response = login("employee@example.test");
        Cookie access = response.getCookie("access_token");
        Cookie refresh = response.getCookie("refresh_token");
        assertThat(access.getMaxAge()).isEqualTo(900);
        assertThat(refresh.getMaxAge()).isEqualTo(604800);
        assertThat(refresh.getPath()).isEqualTo("/api/v1/auth");
        assertThat(refresh.isHttpOnly()).isTrue();
        assertThat(refresh.getSecure()).isTrue();
        assertThat(response.getContentAsString()).doesNotContain(access.getValue(), refresh.getValue());
        mvc.perform(get(ME).cookie(access)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("employee@example.test"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(get(ADMIN).cookie(access)).andExpect(status().isForbidden());
        var rotated = mvc.perform(request("refresh").cookie(refresh)).andExpect(status().isNoContent())
                .andReturn().getResponse();
        Cookie next = rotated.getCookie("refresh_token");
        assertThat(next.getValue()).isNotEqualTo(refresh.getValue());
        mvc.perform(request("refresh").cookie(refresh)).andExpect(status().isUnauthorized());
        var logout = mvc.perform(request("logout").cookie(next)).andExpect(status().isNoContent())
                .andReturn().getResponse();
        assertThat(logout.getCookie("access_token").getMaxAge()).isZero();
        assertThat(logout.getCookie("refresh_token").getMaxAge()).isZero();
        mvc.perform(request("refresh").cookie(next)).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("""
                SELECT revoked_at IS NOT NULL AND token_hash <> ? FROM refresh_sessions s
                JOIN users u ON u.id = s.user_id WHERE u.email = 'employee@example.test'
                """, Boolean.class, next.getValue())).isTrue();
    }

    @RepeatedTest(3)
    void simultaneousRefreshHasOneWinner() throws Exception {
        var email = "race-" + java.util.UUID.randomUUID() + "@example.test";
        var refresh = login(email).getCookie("refresh_token");
        String activeHash = """
                SELECT s.token_hash FROM refresh_sessions s JOIN users u ON u.id = s.user_id
                WHERE u.email = ? AND s.revoked_at IS NULL
                """;
        var previous = jdbc.queryForObject(activeHash, String.class, email);
        var first = request("refresh").cookie(refresh);
        var second = request("refresh").cookie(refresh);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> {
                start.await();
                return mvc.perform(first).andReturn().getResponse().getStatus();
            });
            var b = pool.submit(() -> {
                start.await();
                return mvc.perform(second).andReturn().getResponse().getStatus();
            });
            start.countDown();
            assertThat(new int[]{a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(204, 401);
            assertThat(jdbc.queryForObject(activeHash, String.class, email)).isNotNull().isNotEqualTo(previous);
        }
    }

    @Test
    void adminBootstrapIsIdempotentAndRoleIsEnforced(@Autowired UserService users) throws Exception {
        users.initializeAdmin("other@example.test", "different");
        users.initializeAdmin("admin@example.test", "changed");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE role = 'ADMIN'", Integer.class)).isOne();
        var admin = mvc.perform(credentials("admin@example.test", "example-admin-only"))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("access_token");
        mvc.perform(get(ADMIN)).andExpect(status().isUnauthorized());
        mvc.perform(get(ADMIN).cookie(admin)).andExpect(status().isOk());
    }

    @Test
    void accessChecksCurrentRoleAndActiveFlag() throws Exception {
        String email = "disabled@example.test";
        var login = login(email);
        var access = login.getCookie("access_token");
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE email = ?", email);
        mvc.perform(get(ADMIN).cookie(access)).andExpect(status().isOk());
        jdbc.update("UPDATE users SET role = 'EMPLOYEE', is_active = false WHERE email = ?", email);
        mvc.perform(get(ME).cookie(access)).andExpect(status().isUnauthorized());
        mvc.perform(credentials(email, PASSWORD)).andExpect(status().isUnauthorized());
        mvc.perform(request("refresh").cookie(login.getCookie("refresh_token")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void databaseEnforcesUserAndSessionConstraints() {
        String userSql = """
                INSERT INTO users (email, password_hash, first_name, last_name, role, created_at, updated_at)
                VALUES (?, 'hash', 'a', 'b', 'EMPLOYEE', now(), now())
                """;
        assertThatThrownBy(() -> jdbc.update(userSql, "ADMIN@example.test"))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
        assertThatThrownBy(() -> jdbc.update(userSql, (Object) null))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        String sessionSql = """
                INSERT INTO refresh_sessions (id, user_id, token_hash, created_at, expires_at)
                VALUES (gen_random_uuid(), ?, 'unique-probe', now(), now() + interval '1 day')
                """;
        assertThatThrownBy(() -> jdbc.update(sessionSql, -1))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        Long id = jdbc.queryForObject("SELECT id FROM users WHERE email = 'admin@example.test'", Long.class);
        jdbc.update(sessionSql, id);
        assertThatThrownBy(() -> jdbc.update(sessionSql, id))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    }

    @Test
    void profileOnlyChangesOwnNames() throws Exception {
        var access = login("name@example.test").getCookie("access_token");
        mvc.perform(csrf(patch(ME)).cookie(access).content("""
                {"firstName":" Анна ","email":"other@example.test","role":"ADMIN","id":1,"active":false}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Анна"))
                .andExpect(jsonPath("$.lastName").value("Иванов")).andExpect(jsonPath("$.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.email").value("name@example.test"));
        mvc.perform(csrf(patch(ME)).cookie(access).content("""
                {"lastName":"Иванова"}
                """)).andExpect(status().isOk());
        mvc.perform(csrf(patch(ME)).cookie(access).content("""
                {"firstName":" "}
                """)).andExpect(status().isBadRequest());
        mvc.perform(get(ME).cookie(access)).andExpect(jsonPath("$.firstName").value("Анна"))
                .andExpect(jsonPath("$.lastName").value("Иванова")).andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void changingPasswordRequiresCurrentPasswordAndRevokesRefreshOnBothDevices() throws Exception {
        String email = "change@example.test";
        String path = ME + "/password";
        var first = login(email);
        var second = mvc.perform(credentials(email, PASSWORD)).andReturn().getResponse();
        var access = first.getCookie("access_token");
        String payload = """
                {"currentPassword":"%s","newPassword":"%s"}
                """;
        mvc.perform(put(path).cookie(access).contentType(MediaType.APPLICATION_JSON)
                .content(payload.formatted(PASSWORD, "next-password"))).andExpect(status().isForbidden());
        mvc.perform(csrf(put(path)).cookie(access).content(payload.formatted("wrong", "next-password")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CURRENT_PASSWORD"));
        mvc.perform(csrf(put(path)).cookie(access).content(payload.formatted(PASSWORD, "я".repeat(37))))
                .andExpect(status().isBadRequest());
        var changed = mvc.perform(csrf(put(path)).cookie(access).content(payload.formatted(PASSWORD, "next-password")))
                .andExpect(status().isNoContent()).andReturn().getResponse();
        assertThat(changed.getCookie("access_token").getMaxAge()).isZero();
        assertThat(changed.getCookie("refresh_token").getMaxAge()).isZero();
        for (var device : java.util.List.of(first, second)) {
            mvc.perform(request("refresh").cookie(device.getCookie("refresh_token")))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(get(ME).cookie(second.getCookie("access_token"))).andExpect(status().isOk());
        mvc.perform(credentials(email, PASSWORD)).andExpect(status().isUnauthorized());
        mvc.perform(credentials(email, "next-password")).andExpect(status().isOk());
    }
}
