package kg.course.library.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.course.library.config.OpenApiConfig;
import kg.course.library.entity.User;
import kg.course.library.service.AuthService;
import kg.course.library.service.TokenPair;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Регистрация, вход, обновление токенов и выход (ЛР 6, задания 2–3, доп. задание).
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Аутентификация", description = "Регистрация читателя, вход, refresh, выход")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** Задание 2: 201 + учётная запись; слабый пароль — 400; занятое имя — 409. */
    @PostMapping("/register")
    @Operation(summary = "Регистрация читателя (создаёт читателя и пользователя READER)")
    public ResponseEntity<AccountResponse> register(@Valid @RequestBody RegisterRequest request) {
        User user = authService.registerReader(request.username(), request.password(),
                request.fullName(), request.category());
        return ResponseEntity.created(URI.create("/api/me")).body(AccountResponse.from(user));
    }

    /** Задание 3: 200 + accessToken/tokenType/expiresIn (+ refreshToken); неверные данные — 401. */
    @PostMapping("/login")
    @Operation(summary = "Вход: выдача access- и refresh-токенов")
    public TokenPair login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.username(), request.password());
    }

    /** Доп. задание: новая пара токенов; старый refresh-токен больше недействителен. */
    @PostMapping("/refresh")
    @Operation(summary = "Обновление токенов по refreshToken")
    public TokenPair refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    /** Доп. задание: отзыв всех refresh-токенов текущего пользователя; 204. */
    @PostMapping("/logout")
    @Operation(summary = "Выход: отзыв всех refresh-токенов пользователя")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    public ResponseEntity<Void> logout(Authentication authentication) {
        authService.logout(authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
