package io.github.callistocode443.roombooking.security;

import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class AuthCookies {
    public static final String ACCESS = "access_token";
    public static final String REFRESH = "refresh_token";
    private final boolean secure;

    AuthCookies(@Value("${auth.secure-cookies}") boolean secure) {
        this.secure = secure;
    }

    public void set(HttpServletResponse response, TokenService.Pair pair) {
        write(response, ACCESS, pair.access(), "/api/v1", TokenService.ACCESS_TTL);
        write(response, REFRESH, pair.refresh(), "/api/v1/auth", TokenService.REFRESH_TTL);
    }

    public void clear(HttpServletResponse response) {
        write(response, ACCESS, "", "/api/v1", Duration.ZERO);
        write(response, REFRESH, "", "/api/v1/auth", Duration.ZERO);
    }

    private void write(HttpServletResponse response, String name, String value, String path, Duration ttl) {
        var cookie = ResponseCookie.from(name, value).path(path).maxAge(ttl)
                .httpOnly(true).secure(secure).sameSite("Lax").build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
