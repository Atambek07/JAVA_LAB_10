package kg.course.library.service;

/** ЛР 7: внешний сервис ответил ошибкой (5xx) или недоступен — 502 Bad Gateway. */
public class ExternalServiceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
