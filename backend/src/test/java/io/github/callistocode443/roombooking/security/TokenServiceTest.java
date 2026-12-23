package io.github.callistocode443.roombooking.security;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenServiceTest {
    private static final String KEY = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";
    private static final Instant START = Instant.parse("2026-01-01T10:00:00Z");
    private final TokenService service = at(START);
    private final UUID sessionId = UUID.randomUUID();
    private final TokenService.Pair pair = service.issue(42, sessionId);

    private TokenService at(Instant instant) {
        return new TokenService(Clock.fixed(instant, ZoneOffset.UTC), KEY);
    }

    @Test
    void requiresSignatureAndCorrectPurpose() {
        assertThat(service.accessUser(pair.access())).isEqualTo(42);
        assertThat(service.refreshIdentity(pair.refresh())).isEqualTo(new TokenService.Identity(42, sessionId));
        assertThatThrownBy(() -> service.accessUser(pair.refresh())).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.refreshIdentity(pair.access())).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.accessUser("broken")).isInstanceOf(ApiException.class);
        var other = new TokenService(Clock.fixed(START, ZoneOffset.UTC), KEY.replace('A', 'B'));
        assertThatThrownBy(() -> other.accessUser(pair.access())).isInstanceOf(ApiException.class);
    }

    @Test
    void tokensExpireAtTheirOwnDeadlines() {
        var later = at(START.plusSeconds(900));
        assertThatThrownBy(() -> later.accessUser(pair.access()))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo("ACCESS_TOKEN_EXPIRED"));
        assertThat(later.refreshIdentity(pair.refresh()).userId()).isEqualTo(42);
        assertThatThrownBy(() -> at(START.plusSeconds(604800)).refreshIdentity(pair.refresh()))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void secureFlagDependsOnEnvironment() {
        for (boolean secure : new boolean[]{true, false}) {
            var response = new MockHttpServletResponse();
            new AuthCookies(secure).set(response, pair);
            assertThat(response.getCookies()).hasSize(2).allSatisfy(cookie -> {
                assertThat(cookie.getSecure()).isEqualTo(secure);
                assertThat(cookie.isHttpOnly()).isTrue();
                assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");
            });
        }
    }
}
