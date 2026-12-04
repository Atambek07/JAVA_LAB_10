package kg.course.library.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Запрос создания библиотекаря (POST /api/admin/librarians, ЛР 6, задание 2).
 * Требования к имени и паролю те же, что при регистрации.
 */
public record CreateLibrarianRequest(

        @NotBlank(message = "Имя пользователя обязательно")
        @Pattern(regexp = RegisterRequest.USERNAME_REGEX, message = RegisterRequest.USERNAME_MESSAGE)
        String username,

        @NotNull(message = "Пароль обязателен")
        @Pattern(regexp = RegisterRequest.PASSWORD_REGEX, message = RegisterRequest.PASSWORD_MESSAGE)
        @MaxUtf8Bytes(value = RegisterRequest.PASSWORD_MAX_BYTES, message = RegisterRequest.PASSWORD_BYTES_MESSAGE)
        String password
) {
}
