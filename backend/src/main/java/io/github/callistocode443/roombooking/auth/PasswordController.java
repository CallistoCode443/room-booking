package io.github.callistocode443.roombooking.auth;

import io.github.callistocode443.roombooking.security.AuthCookies;
import io.github.callistocode443.roombooking.user.UserProfile;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class PasswordController {
    private final AuthService auth;
    private final AuthCookies cookies;
    private final CsrfTokenRepository csrfTokens;

    record PasswordChange(
            @NotBlank(message = "Укажите текущий пароль.") String currentPassword,
            @NotBlank(message = "Укажите новый пароль.") String newPassword) {
        @Override
        public String toString() {
            return "PasswordChange[redacted]";
        }
    }

    @SecurityRequirement(name = "access")
    @PutMapping("/api/v1/users/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void change(@AuthenticationPrincipal UserProfile actor, @RequestBody @Valid PasswordChange input,
                HttpServletRequest request, HttpServletResponse response) {
        auth.changePassword(actor.id(), input.currentPassword(), input.newPassword());
        cookies.clear(response);
        csrfTokens.saveToken(null, request, response);
    }
}
