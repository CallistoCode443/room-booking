package io.github.callistocode443.roombooking.security;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import io.github.callistocode443.roombooking.user.UserProfile;
import io.github.callistocode443.roombooking.user.UserService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

@RequiredArgsConstructor
class AccessCookieFilter extends OncePerRequestFilter {
    static final String FAILURE = AccessCookieFilter.class.getName() + ".failure";
    private final TokenService tokens;
    private final UserService users;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/api/v1/auth/") || path.startsWith("/api/v1/health")
                || !path.startsWith("/api/v1/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        var cookie = WebUtils.getCookie(request, AuthCookies.ACCESS);
        if (cookie != null) {
            try {
                var identity = tokens.accessIdentity(cookie.getValue());
                users.accessProfile(identity.userId(), identity.sessionId()).ifPresent(this::authenticate);
            } catch (ApiException invalid) {
                request.setAttribute(FAILURE, invalid);
            }
        }
        chain.doFilter(request, response);
    }

    private void authenticate(UserProfile profile) {
        var role = new SimpleGrantedAuthority("ROLE_" + profile.role());
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(profile, null, List.of(role)));
        SecurityContextHolder.setContext(context);
    }
}
