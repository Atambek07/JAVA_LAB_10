package kg.course.library.service;

/** ЛР 7: внешний сервис не ответил за отведённое время — 504 Gateway Timeout. */
public class ExternalServiceTimeoutException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ExternalServiceTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
