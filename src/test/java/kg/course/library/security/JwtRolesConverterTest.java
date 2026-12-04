package kg.course.library.security;

import kg.course.library.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР 6, задание 3: утверждение {@code roles} превращается в полномочия {@code ROLE_*}.
 * Матрица {@link SecurityMatrixTest} задаёт полномочия явно, поэтому конвертер проверяется здесь.
 */
class JwtRolesConverterTest {

    @Test
    void rolesClaim_becomesRolePrefixedAuthorities_andSubjectIsName() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject("aibek")
                .claim("roles", List.of("READER", "LIBRARIAN"))
                .claim("scope", "ignored")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(900))
                .build();

        var authentication = new SecurityConfig().jwtAuthenticationConverter().convert(jwt);

        assertThat(authentication.getName()).isEqualTo("aibek");
        // Spring Security 7 сам добавляет полномочие фактора входа FACTOR_BEARER; scope не превращается в SCOPE_*
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_READER", "ROLE_LIBRARIAN", "FACTOR_BEARER");
    }
}
