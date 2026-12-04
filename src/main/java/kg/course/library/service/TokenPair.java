package kg.course.library.service;

/**
 * Ответ на вход и обновление токенов (ЛР 6, задание 3 и доп. задание).
 *
 * @param accessToken      JWT для заголовка {@code Authorization: Bearer ...}
 * @param tokenType        всегда {@code Bearer}
 * @param expiresIn        время жизни access-токена, секунды
 * @param refreshToken     случайная строка для POST /api/auth/refresh (в БД — только хеш)
 * @param refreshExpiresIn время жизни refresh-токена, секунды
 */
public record TokenPair(String accessToken, String tokenType, long expiresIn,
                        String refreshToken, long refreshExpiresIn) {
}
