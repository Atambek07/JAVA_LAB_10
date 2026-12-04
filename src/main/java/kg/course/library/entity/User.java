package kg.course.library.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * Учётная запись (ЛР 6, таблица {@code users}, миграция V6__auth_users.sql).
 * <p>
 * Пароль хранится только как BCrypt-хеш. Читатель ({@link Role#READER}) связан
 * со своим читательским билетом; у библиотекаря и администратора билета нет
 * (инвариант проверяется и здесь, и CHECK-ограничением в БД).
 * </p>
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_number")
    private Reader reader;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    /** Конструктор без параметров для JPA (protected). */
    protected User() {
    }

    public User(String username, String passwordHash, Role role, Reader reader) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Имя пользователя не может быть пустым");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("Хеш пароля должен быть задан");
        }
        if (role == null) {
            throw new IllegalArgumentException("Роль должна быть задана");
        }
        if ((role == Role.READER) != (reader != null)) {
            throw new IllegalArgumentException("Читательский билет указывается только для роли READER и для неё обязателен");
        }
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.reader = reader;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public Reader getReader() {
        return reader;
    }

    /** Номер билета читателя или {@code null} для LIBRARIAN/ADMIN. */
    public String getCardNumber() {
        return reader == null ? null : reader.getCardNumber();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public String toString() {
        // password_hash намеренно не выводится
        return "User{id=" + id + ", username='" + username + "', role=" + role + ", enabled=" + enabled + "}";
    }
}
