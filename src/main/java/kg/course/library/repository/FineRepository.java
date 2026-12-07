package kg.course.library.repository;

import kg.course.library.entity.Fine;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** ЛР 10, задание 2: штрафы. */
public interface FineRepository extends JpaRepository<Fine, Long> {

    /** Шестое правило выдачи. */
    boolean existsByReaderCardNumberAndPaidOnIsNull(String cardNumber);

    @EntityGraph(attributePaths = "reader")
    Optional<Fine> findWithReaderById(Long id);

    @EntityGraph(attributePaths = "reader")
    List<Fine> findByReaderCardNumberOrderByAccruedOnDescIdDesc(String cardNumber);

    @EntityGraph(attributePaths = "reader")
    List<Fine> findByPaidOnIsNullOrderByAccruedOnAscIdAsc();

    @EntityGraph(attributePaths = "reader")
    List<Fine> findAllByOrderByAccruedOnDescIdDesc();
}
