package kg.course.library.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Запрос на изменение персоны (PUT /api/persons/{id}).
 */
public record UpdatePersonRequest(
        String name,

        @Min(value = 0, message = "Возраст не может быть отрицательным")
        @Max(value = 150, message = "Возраст не может быть больше 150")
        Integer age
) {
}
