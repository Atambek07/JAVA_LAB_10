package kg.course.library.service;

/** ЛР 10, задание 1: нарушено правило бронирования — 409 Conflict. */
public class ReservationException extends LibraryException {
    public ReservationException(String message) {
        super(message);
    }
}
