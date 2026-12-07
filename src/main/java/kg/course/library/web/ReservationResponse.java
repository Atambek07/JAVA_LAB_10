package kg.course.library.web;

import kg.course.library.entity.Reservation;
import kg.course.library.entity.ReservationStatus;

import java.time.Instant;
import java.time.LocalDate;

/**
 * ЛР 10, задание 1: бронь в ответе API. {@code position} — место в очереди (с 1) для WAITING,
 * {@code heldUntil} — последний день закрепления для HELD.
 */
public record ReservationResponse(
        long id,
        String isbn,
        String title,
        String cardNumber,
        String readerName,
        ReservationStatus status,
        Instant createdAt,
        LocalDate heldUntil,
        Integer position
) {
    public static ReservationResponse from(Reservation r, Integer position) {
        return new ReservationResponse(r.getId(), r.getBook().getIsbn().value(), r.getBook().getTitle(),
                r.getReader().getCardNumber(), r.getReader().getFullName(), r.getStatus(), r.getCreatedAt(),
                r.getHeldUntil(), position);
    }
}
