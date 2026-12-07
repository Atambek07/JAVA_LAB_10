package kg.course.library.web;

import kg.course.library.entity.Fine;

import java.math.BigDecimal;
import java.time.LocalDate;

/** ЛР 10, задание 2: штраф в ответе API. */
public record FineResponse(long id, Long loanId, String cardNumber, String isbn, String title, int daysOverdue,
                           BigDecimal amount, LocalDate accruedOn, LocalDate paidOn, boolean paid) {
    public static FineResponse from(Fine f) {
        return new FineResponse(f.getId(), f.getLoan() == null ? null : f.getLoan().getId(),
                f.getReader().getCardNumber(), f.getBookIsbn(), f.getBookTitle(), f.getDaysOverdue(),
                f.getAmount(), f.getAccruedOn(), f.getPaidOn(), f.isPaid());
    }
}
