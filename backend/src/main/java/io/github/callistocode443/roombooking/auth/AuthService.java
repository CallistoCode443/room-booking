package io.github.callistocode443.roombooking.auth;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import io.github.callistocode443.roombooking.security.TokenService;
import io.github.callistocode443.roombooking.user.UserProfile;
import io.github.callistocode443.roombooking.user.UserService;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AuthService {
    private final UserService users;
    private final TokenService tokens;
    private final RefreshSessions sessions;
    private final Clock clock;

    @Transactional
    public Login login(String email, String password) {
        UserProfile user = users.authenticate(email, password).orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Неверный email или пароль."));
        UUID id = UUID.randomUUID();
        TokenService.Pair pair = tokens.issue(user.id(), id);
        sessions.create(id, user.id(), pair.refresh(), clock.instant());
        return new Login(user, pair);
    }

    @Transactional
    public TokenService.Pair refresh(String token) {
        var owner = tokens.refreshIdentity(token);
        users.activeProfile(owner.userId()).orElseThrow(TokenService::invalid);
        var pair = tokens.issue(owner.userId(), owner.sessionId());
        if (!sessions.rotate(owner, token, pair.refresh(), clock.instant())) {
            throw TokenService.invalid();
        }
        return pair;
    }

    @Transactional
    public void logout(String token) {
        if (token == null) {
            return;
        }
        TokenService.Identity owner;
        try {
            owner = tokens.refreshIdentity(token);
        } catch (ApiException invalidToken) {
            // Даже для просроченной сессии клиенту нужно очистить cookie.
            return;
        }
        sessions.revoke(owner, token, clock.instant());
    }

    @Transactional
    public void changePassword(long userId, String currentPassword, String newPassword) {
        users.changePassword(userId, currentPassword, newPassword);
        sessions.revokeAll(userId, clock.instant());
    }

    record Login(UserProfile profile, TokenService.Pair tokens) {
    }
}
