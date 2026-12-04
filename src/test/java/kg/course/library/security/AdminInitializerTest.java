package kg.course.library.security;

import kg.course.library.ReaderCategory;
import kg.course.library.entity.Reader;
import kg.course.library.entity.Role;
import kg.course.library.entity.User;
import kg.course.library.repository.UserRepository;
import kg.course.library.service.AdminInitializer;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ЛР 6, задание 1: создание администратора при старте. */
class AdminInitializerTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final AdminInitializer initializer = new AdminInitializer(users, encoder, "admin", "Admin12345");

    @Test
    void createsAdmin_whenAbsent() {
        when(users.findByUsername("admin")).thenReturn(Optional.empty());
        when(encoder.encode("Admin12345")).thenReturn("$2a$10$hash");
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));

        initializer.run(null);

        verify(users).save(any(User.class));
    }

    @Test
    void doesNothing_whenAdminExists() {
        when(users.findByUsername("admin")).thenReturn(Optional.of(new User("admin", "$2a$10$x", Role.ADMIN, null)));

        initializer.run(null);

        verify(users, never()).save(any(User.class));
    }

    @Test
    void failsStartup_whenNameTakenByNonAdmin() {
        Reader reader = new Reader("R-00009", "Читатель", ReaderCategory.STUDENT);
        when(users.findByUsername("admin")).thenReturn(Optional.of(new User("admin", "$2a$10$x", Role.READER, reader)));

        assertThatThrownBy(() -> initializer.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_USERNAME='admin'")
                .hasMessageContaining("READER");
        verify(users, never()).save(any(User.class));
    }

    @Test
    void rejectsBlankCredentials() {
        assertThatThrownBy(() -> new AdminInitializer(users, encoder, " ", "x"))
                .isInstanceOf(IllegalStateException.class);
    }
}
