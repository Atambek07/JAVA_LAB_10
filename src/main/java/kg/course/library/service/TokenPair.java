package kg.course.library.service;

/**
 * Ответ на вход (ЛР 6, задание 3).
 *
 * @param accessToken JWT для заголовка {@code Authorization: Bearer ...}
 * @param tokenType   всегда {@code Bearer}
 * @param expiresIn   время жизни access-токена, секунды
 */
public record TokenPair(String accessToken, String tokenType, long expiresIn) {
}
