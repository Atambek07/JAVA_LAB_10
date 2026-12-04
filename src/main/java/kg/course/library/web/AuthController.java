package kg.course.library.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.course.library.entity.User;
import kg.course.library.service.AuthService;
import kg.course.library.service.TokenPair;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Регистрация и вход (ЛР 6, задания 2–3).
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Аутентификация", description = "Регистрация читателя и вход")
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

    /** Задание 3: 200 + accessToken/tokenType/expiresIn; неверные данные — 401. */
    @PostMapping("/login")
    @Operation(summary = "Вход: выдача access-токена")
    public TokenPair login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.username(), request.password());
    }

}
