package kg.course.library.service;

import org.springframework.security.core.AuthenticationException;

/** ЛР 6, доп. задание: токен обновления не найден, уже использован или истёк — 401. */
public class InvalidRefreshTokenException extends AuthenticationException {

    public InvalidRefreshTokenException() {
        super("Токен обновления недействителен или истёк");
    }
}
