package kg.course.library.service;

/** ЛР 10, задание 1: нарушено правило бронирования — 409 Conflict. */
public class ReservationException extends LibraryException {

    private static final long serialVersionUID = 1L;
    public ReservationException(String message) {
        super(message);
    }
}
