package kg.course.library.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import kg.course.library.config.OpenApiConfig;
import kg.course.library.entity.Isbn;
import kg.course.library.service.ReservationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** ЛР 10, задание 1: очередь броней для библиотекаря и администратора. */
@RestController
@RequestMapping("/api/reservations")
@Tag(name = "Брони (библиотекарь)", description = "Очередь броней по книгам")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class ReservationController {

    private final ReservationService reservations;

    public ReservationController(ReservationService reservations) {
        this.reservations = reservations;
    }

    @GetMapping
    @Operation(summary = "Очередь броней",
            description = "С параметром isbn — очередь одной книги, без него — активные брони всех книг; порядок — время создания")
    public List<ReservationResponse> queue(@RequestParam(required = false) String isbn) {
        var list = (isbn == null || isbn.isBlank()) ? reservations.allQueues() : reservations.queue(new Isbn(isbn));
        return list.stream().map(r -> ReservationResponse.from(r, reservations.positionOf(r))).toList();
    }
}
