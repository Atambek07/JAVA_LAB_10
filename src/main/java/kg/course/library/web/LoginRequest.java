package kg.course.library.web;

import jakarta.validation.constraints.NotBlank;

/** Запрос входа (POST /api/auth/login, ЛР 6, задание 3). */
public record LoginRequest(
        @NotBlank(message = "Имя пользователя обязательно") String username,
        @NotBlank(message = "Пароль обязателен") String password
) {
}
