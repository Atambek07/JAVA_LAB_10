package kg.course.library.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import kg.course.library.service.LibraryService;
import kg.course.library.config.OpenApiConfig;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Данные текущего читателя (ЛР 6, задание 4). Номер билета — из утверждения
 * {@code cardNumber} токена, а не из параметра: чужие данные запросить нельзя.
 */
@RestController
@RequestMapping("/api/me")
@Tag(name = "Текущий читатель", description = "Профиль и выдачи читателя по токену")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class MeController {

    private final LibraryService library;
    private final Clock clock;

    public MeController(LibraryService library, Clock clock) {
        this.library = library;
        this.clock = clock;
    }

    @GetMapping
    @Operation(summary = "Профиль текущего читателя")
    public ReaderResponse me(@AuthenticationPrincipal Jwt jwt) {
        return ReaderResponse.from(library.getReader(cardNumber(jwt)));
    }

    @GetMapping("/loans")
    @Operation(summary = "Все выдачи текущего читателя")
    public List<LoanResponse> myLoans(@AuthenticationPrincipal Jwt jwt) {
        LocalDate today = LocalDate.now(clock);
        return library.loansOfReader(cardNumber(jwt)).stream()
                .map(loan -> LoanResponse.from(loan, today))
                .toList();
    }

    private static String cardNumber(Jwt jwt) {
        String cardNumber = jwt.getClaimAsString("cardNumber");
        if (cardNumber == null) {
            // токен READER без билета невозможен при выпуске нашим сервером
            throw new IllegalArgumentException("В токене нет номера читательского билета");
        }
        return cardNumber;
    }
}
