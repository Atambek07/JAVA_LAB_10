package kg.course.library.repository;

import kg.course.library.entity.RefreshToken;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Репозиторий токенов обновления (ЛР 6, доп. задание).
 */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** Токен по хешу вместе с пользователем и его читателем (для выпуска новой пары). */
    @EntityGraph(attributePaths = {"user", "user.reader"})
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /** Отзыв всех токенов обновления пользователя (logout). */
    @Modifying
    @Query("delete from RefreshToken t where t.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
