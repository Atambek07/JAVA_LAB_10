package kg.course.library.service;

import kg.course.library.entity.Person;
import kg.course.library.repository.PersonRepository;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Сервисный слой «Персоны» — CRUD по таблице {@code persons}
 * (миграции V3__add.sql, V5__rename_users_to_persons.sql). Дополнение лабораторной работы № 5.
 */
@Service
public class PersonService {

    private final PersonRepository personRepository;

    public PersonService(PersonRepository personRepository) {
        this.personRepository = personRepository;
    }

    /** Список персон с пагинацией. */
    @Transactional(readOnly = true)
    public Page<Person> findAll(org.springframework.data.domain.Pageable pageable) {
        return personRepository.findAllByOrderByIdAsc(pageable);
    }

    /** Поиск персоны по идентификатору. */
    @Transactional(readOnly = true)
    public Optional<Person> findUser(long id) {
        return personRepository.findById(id);
    }

    /** Персона по идентификатору; если отсутствует — {@link NotFoundException} (404). */
    @Transactional(readOnly = true)
    public Person getUser(long id) {
        return findUser(id).orElseThrow(() ->
                new NotFoundException("Персона с id " + id + " не найдена"));
    }

    /**
     * Регистрация персоны. ИНН уникален: повторная регистрация того же
     * ИНН — {@link IllegalStateException} (409).
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Person register(Person person) {
        if (personRepository.existsByInn(person.getInn())) {
            throw new IllegalStateException("Персона с ИНН " + person.getInn() + " уже зарегистрирована");
        }
        return personRepository.save(person);
    }

    /** Изменение имени и возраста персоны. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Person update(long id, String name, Integer age) {
        Person person = getUser(id);
        person.setName(name);
        person.setAge(age);
        return personRepository.save(person);
    }

    /** Удаление персоны; если отсутствует — {@link NotFoundException} (404). */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void remove(long id) {
        Person person = getUser(id);
        personRepository.delete(person);
    }
}
