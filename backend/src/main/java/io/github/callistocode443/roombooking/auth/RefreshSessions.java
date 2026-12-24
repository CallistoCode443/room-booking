package io.github.callistocode443.roombooking.auth;

import io.github.callistocode443.roombooking.security.TokenService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RefreshSessions {
    private final JdbcTemplate jdbc;

    void create(UUID id, long userId, String token, Instant now) {
        jdbc.update("""
                INSERT INTO refresh_sessions (id, user_id, token_hash, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?)
                """, id, userId, hash(token), Timestamp.from(now), Timestamp.from(now.plus(TokenService.REFRESH_TTL)));
    }

    boolean rotate(TokenService.Identity owner, String previous, String next, Instant now) {
        // Проверка и замена в одном UPDATE дают только одному запросу право на ротацию.
        return jdbc.update("""
                UPDATE refresh_sessions SET token_hash = ?, expires_at = ?
                WHERE id = ? AND user_id = ? AND token_hash = ? AND revoked_at IS NULL AND expires_at > ?
                """, hash(next), Timestamp.from(now.plus(TokenService.REFRESH_TTL)),
                owner.sessionId(), owner.userId(), hash(previous), Timestamp.from(now)) == 1;
    }

    public void block(long userId, Instant now) {
        jdbc.update("""
                UPDATE refresh_sessions SET revoked_at = COALESCE(revoked_at, ?), access_revoked = TRUE
                WHERE user_id = ? AND NOT access_revoked
                """, Timestamp.from(now), userId);
    }

    public void revokeAll(long userId, Instant now) {
        jdbc.update("""
                UPDATE refresh_sessions SET revoked_at = ?
                WHERE user_id = ? AND revoked_at IS NULL
                """, Timestamp.from(now), userId);
    }

    void revoke(TokenService.Identity owner, String token, Instant now) {
        jdbc.update("""
                UPDATE refresh_sessions SET revoked_at = ?
                WHERE id = ? AND user_id = ? AND token_hash = ? AND revoked_at IS NULL
                """, Timestamp.from(now), owner.sessionId(), owner.userId(), hash(token));
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }
}
