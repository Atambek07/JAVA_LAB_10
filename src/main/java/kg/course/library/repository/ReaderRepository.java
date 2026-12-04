package kg.course.library.repository;

import kg.course.library.entity.Reader;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Репозиторий читателей — используются стандартные методы {@link JpaRepository}.
 */
public interface ReaderRepository extends JpaRepository<Reader, String> {

    /** ЛР 6: следующее число для автономера билета при регистрации (последовательность из V6). */
    @Query(value = "select nextval('reader_card_seq')", nativeQuery = true)
    long nextCardSequence();
}
