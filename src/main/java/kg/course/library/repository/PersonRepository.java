package kg.course.library.repository;

import kg.course.library.entity.Person;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Репозиторий персон (таблица {@code persons}).
 */
public interface PersonRepository extends JpaRepository<Person, Long> {

    /** Персона по ИНН (уникальный столбец). */
    Optional<Person> findByInn(Long inn);

    /** Есть ли персона с таким ИНН. */
    boolean existsByInn(Long inn);

    /** Персоны с пагинацией, отсортированные по id. */
    Page<Person> findAllByOrderByIdAsc(Pageable pageable);
}
