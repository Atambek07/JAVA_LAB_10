package kg.course.library.web;

import jakarta.validation.constraints.NotBlank;

/** ЛР 10, задание 1: тело POST /api/me/reservations. */
public record ReservationRequest(@NotBlank(message = "ISBN обязателен") String isbn) {
}
