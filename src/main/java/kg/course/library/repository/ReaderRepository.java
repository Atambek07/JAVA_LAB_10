package kg.course.library.repository;

import kg.course.library.entity.Reader;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Репозиторий читателей — используются стандартные методы {@link JpaRepository}.
 */
public interface ReaderRepository extends JpaRepository<Reader, String> {

    /** ЛР 6: следующее число для автономера билета при регистрации (последовательность из V6). */
    /** ЛР 10: блокировка строки читателя — лимит из 3 активных броней не обходится параллельными запросами. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reader r where r.cardNumber = :cardNumber")
    java.util.Optional<kg.course.library.entity.Reader> findForUpdate(
            @org.springframework.data.repository.query.Param("cardNumber") String cardNumber);

    @Query(value = "select nextval('reader_card_seq')", nativeQuery = true)
    long nextCardSequence();
}
