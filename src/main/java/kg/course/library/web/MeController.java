package kg.course.library.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.course.library.entity.Isbn;
import kg.course.library.service.FineService;
import kg.course.library.service.LibraryService;
import kg.course.library.service.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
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
    private final ReservationService reservations;
    private final FineService fines;
    private final Clock clock;

    public MeController(LibraryService library, ReservationService reservations, FineService fines, Clock clock) {
        this.library = library;
        this.reservations = reservations;
        this.fines = fines;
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

    @GetMapping("/fines")
    @Operation(summary = "Штрафы текущего читателя (ЛР 10)")
    public List<FineResponse> myFines(@AuthenticationPrincipal Jwt jwt) {
        return fines.finesOf(cardNumber(jwt)).stream().map(FineResponse::from).toList();
    }

    @GetMapping("/reservations")
    @Operation(summary = "Брони текущего читателя (ЛР 10)", description = "Все брони, новые сверху; position — место в очереди")
    public List<ReservationResponse> myReservations(@AuthenticationPrincipal Jwt jwt) {
        return reservations.reservationsOf(cardNumber(jwt)).stream()
                .map(r -> ReservationResponse.from(r, reservations.positionOf(r)))
                .toList();
    }

    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Забронировать книгу (ЛР 10)",
            description = "Только если свободных экземпляров нет; не более 1 активной брони на книгу и 3 всего — иначе 409")
    public ReservationResponse reserve(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReservationRequest request) {
        var reservation = reservations.reserve(cardNumber(jwt), new Isbn(request.isbn()));
        return ReservationResponse.from(reservation, reservations.positionOf(reservation));
    }

    @DeleteMapping("/reservations/{id}")
    @Operation(summary = "Отменить свою бронь (ЛР 10)", description = "Чужая или несуществующая бронь — 404, уже не активная — 409")
    public ReservationResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ReservationResponse.from(reservations.cancel(cardNumber(jwt), id), null);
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
