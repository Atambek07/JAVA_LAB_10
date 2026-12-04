package kg.course.library.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.course.library.config.OpenApiConfig;
import kg.course.library.entity.User;
import kg.course.library.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/** Администрирование (ЛР 6, задание 2): только ADMIN. */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Администрирование", description = "Создание библиотекарей")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class AdminController {

    private final AuthService authService;

    public AdminController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/librarians")
    @Operation(summary = "Создать библиотекаря")
    public ResponseEntity<AccountResponse> createLibrarian(@Valid @RequestBody CreateLibrarianRequest request) {
        User user = authService.createLibrarian(request.username(), request.password());
        return ResponseEntity.created(URI.create("/api/admin/librarians/" + user.getId()))
                .body(AccountResponse.from(user));
    }
}
