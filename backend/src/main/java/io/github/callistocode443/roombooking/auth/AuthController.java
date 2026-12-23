package io.github.callistocode443.roombooking.auth;

import io.github.callistocode443.roombooking.security.AuthCookies;
import io.github.callistocode443.roombooking.user.UserProfile;
import io.github.callistocode443.roombooking.user.UserService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
class AuthController {
    private final AuthService auth;
    private final UserService users;
    private final AuthCookies cookies;
    private final CsrfTokenRepository csrfTokens;

    @GetMapping("/csrf")
    CsrfResponse csrf(CsrfToken csrf) {
        return new CsrfResponse(csrf.getHeaderName(), csrf.getToken());
    }

    @SecurityRequirement(name = "csrf")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    UserProfile register(@RequestBody @Valid Registration form) {
        return users.register(form.email(), form.password(), form.firstName(), form.lastName());
    }

    @SecurityRequirement(name = "csrf")
    @PostMapping("/login")
    UserProfile login(@RequestBody @Valid Credentials form, HttpServletRequest request, HttpServletResponse response) {
        var login = auth.login(form.email(), form.password());
        csrfTokens.saveToken(null, request, response);
        cookies.set(response, login.tokens());
        return login.profile();
    }

    @SecurityRequirement(name = "csrf")
    @PostMapping("/refresh")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void refresh(@Parameter(hidden = true) @CookieValue(name = AuthCookies.REFRESH, required = false) String token,
                 HttpServletResponse response) {
        cookies.set(response, auth.refresh(token));
    }

    @SecurityRequirement(name = "csrf")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Parameter(hidden = true) @CookieValue(name = AuthCookies.REFRESH, required = false) String token,
                HttpServletRequest request, HttpServletResponse response) {
        auth.logout(token);
        cookies.clear(response);
        csrfTokens.saveToken(null, request, response);
    }

    record CsrfResponse(String headerName, String token) {
    }

    record Registration(
            @NotBlank(message = "Укажите имя.") @Size(max = 100, message = "Максимум 100 символов.") String firstName,
            @NotBlank(message = "Укажите фамилию.") @Size(max = 100, message = "Максимум 100 символов.") String lastName,
            @NotBlank(message = "Укажите email.") @Email(message = "Некорректный email.")
            @Size(max = 255, message = "Максимум 255 символов.") String email,
            @NotBlank(message = "Укажите пароль.") String password) {
        @Override
        public String toString() {
            return "Registration[redacted]";
        }
    }

    record Credentials(
            @NotBlank(message = "Укажите email.") @Email(message = "Некорректный email.")
            @Size(max = 255, message = "Максимум 255 символов.") String email,
            @NotBlank(message = "Укажите пароль.") String password) {
        @Override
        public String toString() {
            return "Credentials[redacted]";
        }
    }
}
