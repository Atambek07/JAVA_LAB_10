package kg.course.library.web;

import kg.course.library.entity.Person;

/**
 * Ответ API, представляющий персону.
 */
public record PersonResponse(
        long id,
        String name,
        Integer age,
        Long inn
) {

    public static PersonResponse from(Person person) {
        return new PersonResponse(person.getId(), person.getName(), person.getAge(), person.getInn());
    }
}
