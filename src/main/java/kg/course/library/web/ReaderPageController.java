package kg.course.library.web;

import kg.course.library.entity.Reservation;
import kg.course.library.entity.Fine;
import kg.course.library.service.FineService;
import kg.course.library.service.ReservationException;
import kg.course.library.service.ReservationService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import kg.course.library.service.LibraryService;
import kg.course.library.service.NotFoundException;
import kg.course.library.service.AuthService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.Clock;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * ЛР 8, задание 6: «Мои книги» — выдачи текущего читателя. Номер билета берётся из учётной
 * записи вошедшего пользователя, а не из параметра: чужие выдачи открыть нельзя.
 */
@Controller
public class ReaderPageController {

    private final LibraryService library;
    private final AuthService accounts;
    private final ReservationService reservations;
    private final FineService fines;
    private final Clock clock;

    /** ЛР 10: строка таблицы броней — бронь и место в очереди. */
    public record ReservationRow(Reservation reservation, Integer position) {
    }

    public ReaderPageController(LibraryService library, AuthService accounts, ReservationService reservations,
                                FineService fines, Clock clock) {
        this.library = library;
        this.accounts = accounts;
        this.reservations = reservations;
        this.fines = fines;
        this.clock = clock;
    }

    @GetMapping("/me/loans")
    public String myLoans(Authentication authentication, Model model) {
        String card = cardOf(authentication);
        LocalDate today = LocalDate.now(clock);
        model.addAttribute("reader", library.getReader(card));
        model.addAttribute("rows", library.loansOfReader(card).stream()
                .map(loan -> new LoansPageController.LoanRow(loan, loan.isOverdue(today)))
                .toList());
        // ЛР 10, задание 1: брони читателя
        model.addAttribute("reservations", reservations.reservationsOf(card).stream()
                .map(r -> new ReservationRow(r, reservations.positionOf(r)))
                .toList());
        // ЛР 10, задание 2: штрафы и сумма к оплате
        List<Fine> myFines = fines.finesOf(card);
        model.addAttribute("fines", myFines);
        model.addAttribute("finesDue", myFines.stream().filter(f -> !f.isPaid())
                .map(Fine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        return "me/loans";
    }

    /** ЛР 10, задание 1: отмена своей брони со страницы «Мои книги». */
    @PostMapping("/me/reservations/{id}/cancel")
    public String cancelReservation(@PathVariable long id, Authentication authentication, RedirectAttributes redirect) {
        try {
            reservations.cancel(cardOf(authentication), id);
            redirect.addFlashAttribute("message", "Бронь отменена");
        } catch (ReservationException | org.springframework.dao.OptimisticLockingFailureException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/me/loans";
    }

    private String cardOf(Authentication authentication) {
        return accounts.cardNumberOf(authentication.getName())
                .orElseThrow(() -> new NotFoundException("У пользователя нет читательского билета"));
    }
}
