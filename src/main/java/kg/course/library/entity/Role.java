package kg.course.library.entity;

/**
 * Роль учётной записи (ЛР 6). В БД хранится строкой (CHECK в V6__auth_users.sql),
 * в JWT попадает в утверждение {@code roles}, в Spring Security — как {@code ROLE_<имя>}.
 */
public enum Role {
    READER,
    LIBRARIAN,
    ADMIN
}
