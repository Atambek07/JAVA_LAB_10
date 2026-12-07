package kg.course.library.service;

import java.time.LocalDate;

/** ЛР 10: экземпляр закреплён за читателем — уведомление уходит после фиксации транзакции. */
public record ReservationHeldEvent(Long reservationId, String isbn, String title, String cardNumber,
                                   LocalDate heldUntil) {
}
