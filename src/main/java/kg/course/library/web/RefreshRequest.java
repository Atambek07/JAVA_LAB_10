package kg.course.library.web;

import jakarta.validation.constraints.NotBlank;

/** Запрос обновления токенов (POST /api/auth/refresh, ЛР 6, доп. задание). */
public record RefreshRequest(
        @NotBlank(message = "Токен обновления обязателен") String refreshToken
) {
}
