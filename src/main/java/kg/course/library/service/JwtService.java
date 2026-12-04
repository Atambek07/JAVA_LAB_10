package kg.course.library.service;

import kg.course.library.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Выпуск access-токенов JWT (ЛР 6, задание 3).
 * <p>
 * Время берётся из системных часов, а не из бина {@code Clock}: бин в тестах
 * фиксирован на прошлую дату, а {@code JwtDecoder} проверяет {@code exp} по
 * реальному времени — токен оказался бы просроченным сразу после выпуска.
 * </p>
 */
@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final Duration accessTtl;

    public JwtService(JwtEncoder jwtEncoder, @Value("${app.jwt.access-ttl}") Duration accessTtl) {
        this.jwtEncoder = jwtEncoder;
        this.accessTtl = accessTtl;
    }

    /** Токен с утверждениями sub, roles, cardNumber (только для читателя), iat, exp. */
    public String issueAccessToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .subject(user.getUsername())
                .claim("roles", List.of(user.getRole().name()))
                .issuedAt(now)
                .expiresAt(now.plus(accessTtl));
        if (user.getCardNumber() != null) {
            claims.claim("cardNumber", user.getCardNumber());
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    public long accessTtlSeconds() {
        return accessTtl.toSeconds();
    }
}
