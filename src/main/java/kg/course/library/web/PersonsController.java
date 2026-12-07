package kg.course.library.web;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import kg.course.library.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.course.library.service.NotFoundException;
import kg.course.library.service.PersonService;
import kg.course.library.entity.Person;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * REST-контроллер персон (таблица {@code persons}, миграции V3__add.sql, V5__rename_users_to_persons.sql).
 */
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@RestController
@RequestMapping("/api/persons")
@Tag(name = "Персоны", description = "CRUD персон")
public class PersonsController {

    private final PersonService personService;

    public PersonsController(PersonService personService) {
        this.personService = personService;
    }

    /** Список персон с пагинацией. */
    @GetMapping
    @Operation(summary = "Список персон")
    public PageResponse<PersonResponse> findAll(@PageableDefault(size = 10) Pageable pageable) {
        Page<Person> page = personService.findAll(pageable);
        return PageResponse.from(page.map(PersonResponse::from));
    }

    /** Персона по идентификатору. */
    @GetMapping("/{id}")
    @Operation(summary = "Персона по id")
    public PersonResponse findById(@PathVariable long id) {
        return PersonResponse.from(personService.getUser(id));
    }

    /**
     * Создание персоны. Повторный ИНН — 409 Conflict.
     */
    @PostMapping
    @Operation(summary = "Создать персону")
    public ResponseEntity<PersonResponse> create(@Valid @RequestBody CreatePersonRequest request) {
        Person person = personService.register(new Person(request.name(), request.age(), request.inn()));
        PersonResponse body = PersonResponse.from(person);
        return ResponseEntity.created(URI.create("/api/persons/" + person.getId())).body(body);
    }

    /** Изменение имени и возраста персоны. */
    @PutMapping("/{id}")
    @Operation(summary = "Изменить персону")
    public PersonResponse update(@PathVariable long id, @Valid @RequestBody UpdatePersonRequest request) {
        return PersonResponse.from(personService.update(id, request.name(), request.age()));
    }

    /** Удаление персоны. */
    @DeleteMapping("/{id}")
    @Operation(summary = "Удалить персону")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        personService.remove(id);
        return ResponseEntity.noContent().build();
    }
}
