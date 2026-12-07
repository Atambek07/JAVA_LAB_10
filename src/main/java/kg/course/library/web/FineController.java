package kg.course.library.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import kg.course.library.config.OpenApiConfig;
import kg.course.library.service.FineService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** ЛР 10, задание 2: штрафы для библиотекаря и администратора. */
@RestController
@RequestMapping("/api/fines")
@Tag(name = "Штрафы", description = "Список штрафов и отметка об оплате")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class FineController {

    private final FineService fines;
    private final Clock clock;

    public FineController(FineService fines, Clock clock) {
        this.fines = fines;
        this.clock = clock;
    }

    @GetMapping
    @Operation(summary = "Штрафы", description = "cardNumber — одного читателя; unpaid=true — только неоплаченные")
    public List<FineResponse> list(@RequestParam(required = false) String cardNumber,
                                   @RequestParam(defaultValue = "false") boolean unpaid) {
        return fines.search(cardNumber, unpaid).stream().map(FineResponse::from).toList();
    }

    @PostMapping("/{id}/pay")
    @Operation(summary = "Отметить оплату штрафа", description = "Нет штрафа — 404, уже оплачен — 409")
    public FineResponse pay(@PathVariable long id) {
        return FineResponse.from(fines.pay(id, LocalDate.now(clock)));
    }
}
