package kg.course.library.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kg.course.library.entity.ReaderCategory;

/**
 * ЛР 10: веб-форма регистрации читателя (/register). Те же правила, что у POST /api/auth/register
 * ({@link RegisterRequest}), плюс повтор пароля. JavaBean, а не record: th:field читает свойства через геттеры.
 */
public class RegisterForm {

    @NotBlank(message = "Имя пользователя обязательно")
    @Pattern(regexp = RegisterRequest.USERNAME_REGEX, message = RegisterRequest.USERNAME_MESSAGE)
    private String username;

    @NotNull(message = "Пароль обязателен")
    @Pattern(regexp = RegisterRequest.PASSWORD_REGEX, message = RegisterRequest.PASSWORD_MESSAGE)
    @MaxUtf8Bytes(value = RegisterRequest.PASSWORD_MAX_BYTES, message = RegisterRequest.PASSWORD_BYTES_MESSAGE)
    private String password;

    @NotBlank(message = "Повторите пароль")
    private String confirmPassword;

    @NotBlank(message = "ФИО обязательно")
    @Size(max = 255, message = "ФИО не длиннее 255 символов")
    private String fullName;

    @NotNull(message = "Выберите категорию")
    private ReaderCategory category = ReaderCategory.STUDENT;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username == null ? null : username.trim();
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getConfirmPassword() {
        return confirmPassword;
    }

    public void setConfirmPassword(String confirmPassword) {
        this.confirmPassword = confirmPassword;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName == null ? null : fullName.trim();
    }

    public ReaderCategory getCategory() {
        return category;
    }

    public void setCategory(ReaderCategory category) {
        this.category = category;
    }
}
