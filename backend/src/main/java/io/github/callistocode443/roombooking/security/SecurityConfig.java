package io.github.callistocode443.roombooking.security;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import io.github.callistocode443.roombooking.user.UserService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {
    @Bean
    PasswordEncoder passwords() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    CsrfTokenRepository csrfTokens(@Value("${auth.secure-cookies}") boolean secure) {
        var repository = new CookieCsrfTokenRepository();
        repository.setCookieCustomizer(cookie -> cookie.path("/").httpOnly(true).secure(secure).sameSite("Lax"));
        return repository;
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, TokenService tokens, UserService users,
            CsrfTokenRepository csrfTokens,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens))
                .authorizeHttpRequests(routes -> routes
                        .requestMatchers("/api/v1/auth/csrf", "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/refresh", "/api/v1/auth/logout",
                                "/api/v1/health", "/api/v1/health/liveness", "/api/v1/health/readiness",
                                "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/bookings").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.HEAD, "/api/v1/bookings").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/rooms/**", "/api/v1/equipment/**").authenticated()
                        .requestMatchers("/api/v1/reports/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/admin/**", "/api/v1/rooms/**", "/api/v1/equipment/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(errorsConfig -> errorsConfig
                        .authenticationEntryPoint((request, response, cause) -> {
                            var failure = request.getAttribute(AccessCookieFilter.FAILURE);
                            errors.resolveException(request, response, null,
                                    failure instanceof ApiException ex ? ex : TokenService.invalid());
                        })
                        .accessDeniedHandler((request, response, cause) ->
                                errors.resolveException(request, response, null, new ApiException(
                                        HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Доступ запрещён."))))
                .addFilterBefore(new AccessCookieFilter(tokens, users), AnonymousAuthenticationFilter.class)
                .build();
    }
}
