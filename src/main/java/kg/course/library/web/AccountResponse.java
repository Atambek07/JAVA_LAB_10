package kg.course.library.web;

import kg.course.library.entity.Role;
import kg.course.library.entity.User;

/** Учётная запись в ответах API (без хеша пароля). cardNumber — только у читателя. */
public record AccountResponse(long id, String username, Role role, String cardNumber) {

    public static AccountResponse from(User user) {
        return new AccountResponse(user.getId(), user.getUsername(), user.getRole(), user.getCardNumber());
    }
}
