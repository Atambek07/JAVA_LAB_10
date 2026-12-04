package kg.course.library.config;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Задание 7: схема безопасности bearerAuth для Swagger UI (кнопка Authorize).
 * Применяется к защищённым контроллерам аннотацией
 * {@code @SecurityRequirement(name = "bearerAuth")}.
 */
@Configuration
@SecurityScheme(
        name = OpenApiConfig.BEARER_AUTH,
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Access-токен из POST /api/auth/login (без префикса Bearer)")
public class OpenApiConfig {

    public static final String BEARER_AUTH = "bearerAuth";
}
