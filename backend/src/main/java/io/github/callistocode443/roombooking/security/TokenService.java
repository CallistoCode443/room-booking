package io.github.callistocode443.roombooking.security;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

@Service
public class TokenService {
    public static final Duration ACCESS_TTL = Duration.ofMinutes(15);
    public static final Duration REFRESH_TTL = Duration.ofDays(7);
    private static final String ISSUER = "room-booking";

    private final Clock clock;
    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final JwtTimestampValidator timestamps;

    TokenService(Clock clock, @Value("${auth.jwt-secret}") String secret) {
        this.clock = clock;
        byte[] bytes = Base64.getDecoder().decode(secret);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET requires at least 32 random bytes in Base64");
        }
        var key = new SecretKeySpec(bytes, "HmacSHA256");
        encoder = NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
        decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new JwtIssuerValidator(ISSUER));
        timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        timestamps.setAllowEmptyExpiryClaim(false);
    }

    public Pair issue(long userId, UUID sessionId) {
        Instant now = clock.instant();
        return new Pair(sign(userId, sessionId, "access", now, ACCESS_TTL),
                sign(userId, sessionId, "refresh", now, REFRESH_TTL));
    }

    private String sign(long userId, UUID sessionId, String kind, Instant now, Duration lifetime) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER).subject(Long.toString(userId)).id(UUID.randomUUID().toString())
                .claim("sid", sessionId.toString()).claim("kind", kind)
                .issuedAt(now).expiresAt(now.plus(lifetime)).build();
        return encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    public long accessUser(String token) {
        return accessIdentity(token).userId();
    }

    public Identity accessIdentity(String token) {
        return verify(token, "access");
    }

    public Identity refreshIdentity(String token) {
        return verify(token, "refresh");
    }

    private Identity verify(String token, String kind) {
        if (token == null || token.isBlank()) {
            throw invalid();
        }
        try {
            Jwt jwt = decoder.decode(token);
            if (!kind.equals(jwt.getClaimAsString("kind")) || jwt.getExpiresAt() == null
                    || jwt.getClaimAsString("sid") == null) {
                throw invalid();
            }
            if (!clock.instant().isBefore(jwt.getExpiresAt())) {
                if (kind.equals("access")) {
                    throw new ApiException(HttpStatus.UNAUTHORIZED, "ACCESS_TOKEN_EXPIRED", "Срок входа истёк.");
                }
                throw invalid();
            }
            if (timestamps.validate(jwt).hasErrors()) {
                throw invalid();
            }
            return new Identity(Long.parseLong(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString("sid")));
        } catch (JwtException | IllegalArgumentException error) {
            throw invalid();
        }
    }

    public static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED", "Требуется вход.");
    }

    public record Identity(long userId, UUID sessionId) {
    }

    public record Pair(String access, String refresh) {
        @Override
        public String toString() {
            return "Pair[redacted]";
        }
    }
}
