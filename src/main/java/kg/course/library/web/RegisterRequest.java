package kg.course.library.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kg.course.library.entity.ReaderCategory;

/**
 * Запрос регистрации читателя (POST /api/auth/register, ЛР 6, задание 2).
 */
public record RegisterRequest(

        @NotBlank(message = "Имя пользователя обязательно")
        @Pattern(regexp = USERNAME_REGEX, message = USERNAME_MESSAGE)
        String username,

        @NotNull(message = "Пароль обязателен")
        @Pattern(regexp = PASSWORD_REGEX, message = PASSWORD_MESSAGE)
        @MaxUtf8Bytes(value = PASSWORD_MAX_BYTES, message = PASSWORD_BYTES_MESSAGE)
        String password,

        @NotBlank(message = "ФИО обязательно")
        @Size(max = 255, message = "ФИО не длиннее 255 символов")
        String fullName,

        @NotNull(message = "Категория обязательна (STUDENT, TEACHER, GUEST)")
        ReaderCategory category
) {
    /** 3–50 символов: латиница, цифры, точка, дефис, подчёркивание. */
    public static final String USERNAME_REGEX = "^[A-Za-z0-9._-]{3,50}$";
    public static final String USERNAME_MESSAGE =
            "Имя пользователя: 3–50 символов, латинские буквы, цифры, точка, дефис, подчёркивание";

    /** Не менее 8 символов, есть хотя бы одна буква и одна цифра. */
    public static final String PASSWORD_REGEX = "^(?=.*\\p{L})(?=.*\\d).{8,}$";
    public static final String PASSWORD_MESSAGE =
            "Пароль: не менее 8 символов, должен содержать буквы и цифры";

    /** Предел BCrypt — 72 байта UTF-8 (≈ 72 латинских или 36 кириллических символов). */
    public static final int PASSWORD_MAX_BYTES = 72;
    public static final String PASSWORD_BYTES_MESSAGE =
            "Пароль слишком длинный: не более 72 байт (72 латинских или 36 кириллических символов)";
}
