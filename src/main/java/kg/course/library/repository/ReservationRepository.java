package kg.course.library.repository;

import kg.course.library.entity.Isbn;
import kg.course.library.entity.Reservation;
import kg.course.library.entity.ReservationStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** ЛР 10, задание 1: брони и очередь. Порядок очереди — created_at, затем id. */
public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    /** Бронь вместе с книгой и читателем — ответ API строится после закрытия транзакции. */
    @EntityGraph(attributePaths = {"book", "reader"})
    Optional<Reservation> findWithBookAndReaderById(Long id);

    long countByReaderCardNumberAndStatusIn(String cardNumber, Collection<ReservationStatus> statuses);

    Optional<Reservation> findFirstByBookIsbnAndReaderCardNumberAndStatusIn(
            Isbn isbn, String cardNumber, Collection<ReservationStatus> statuses);

    long countByBookIsbnAndStatus(Isbn isbn, ReservationStatus status);

    /** Закреплённые за другими читателями экземпляры книги. */
    long countByBookIsbnAndStatusAndReaderCardNumberNot(Isbn isbn, ReservationStatus status, String cardNumber);

    /** Первый в очереди. */
    Optional<Reservation> findFirstByBookIsbnAndStatusOrderByCreatedAtAscIdAsc(Isbn isbn, ReservationStatus status);

    /** Очередь книги (активные брони по порядку). */
    @EntityGraph(attributePaths = {"book", "reader"})
    List<Reservation> findByBookIsbnAndStatusInOrderByCreatedAtAscIdAsc(Isbn isbn, Collection<ReservationStatus> statuses);

    /** Все активные брони — очереди всех книг. */
    @EntityGraph(attributePaths = {"book", "reader"})
    List<Reservation> findByStatusInOrderByBookIsbnAscCreatedAtAscIdAsc(Collection<ReservationStatus> statuses);

    /** Брони читателя, новые сверху. */
    @EntityGraph(attributePaths = {"book", "reader"})
    List<Reservation> findByReaderCardNumberOrderByCreatedAtDescIdDesc(String cardNumber);

    /** Место в очереди: сколько ожидающих броней книги создано раньше этой (плюс один — в сервисе). */
    @Query("select count(r) from Reservation r where r.book.isbn = :isbn and r.status = :status"
            + " and (r.createdAt < :createdAt or (r.createdAt = :createdAt and r.id < :id))")
    long countAhead(@Param("isbn") Isbn isbn, @Param("status") ReservationStatus status,
                    @Param("createdAt") java.time.Instant createdAt, @Param("id") Long id);

    /** Истёкшие закрепления: последний день закрепления раньше {@code date}. */
    @EntityGraph(attributePaths = {"book", "reader"})
    List<Reservation> findByStatusAndHeldUntilBeforeOrderByIdAsc(ReservationStatus status, LocalDate date);
}
