package kg.course.library.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.course.library.config.OpenApiConfig;
import kg.course.library.entity.User;
import kg.course.library.service.AuthService;
import kg.course.library.entity.AuditAction;
import kg.course.library.service.AuditService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDate;

/** Администрирование (ЛР 6, задание 2): только ADMIN. */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Администрирование", description = "Создание библиотекарей, журнал действий")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class AdminController {

    private final AuthService authService;
    private final AuditService auditService;

    public AdminController(AuthService authService, AuditService auditService) {
        this.authService = authService;
        this.auditService = auditService;
    }

    /** ЛР 10, задание 3: журнал действий, новые записи сверху. */
    @GetMapping("/audit")
    @Operation(summary = "Журнал действий",
            description = "Фильтры: username, action, период from–to (даты включительно); page с 0, size 1–100")
    public PageResponse<AuditResponse> audit(@RequestParam(required = false) String username,
                                             @RequestParam(required = false) AuditAction action,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("page должен быть ≥ 0, size — от 1 до 100");
        }
        return PageResponse.from(auditService.search(username, action, from, to,
                        PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))))
                .map(AuditResponse::from));
    }

    @PostMapping("/librarians")
    @Operation(summary = "Создать библиотекаря")
    public ResponseEntity<AccountResponse> createLibrarian(@Valid @RequestBody CreateLibrarianRequest request) {
        User user = authService.createLibrarian(request.username(), request.password());
        return ResponseEntity.created(URI.create("/api/admin/librarians/" + user.getId()))
                .body(AccountResponse.from(user));
    }
}
