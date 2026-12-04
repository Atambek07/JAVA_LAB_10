package kg.course.library.service;

import kg.course.library.entity.Role;
import kg.course.library.entity.User;
import kg.course.library.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Задание 1: при старте создаёт администратора, если его ещё нет.
 * Имя и пароль — из переменных окружения ADMIN_USERNAME и ADMIN_PASSWORD.
 */
@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String password;

    public AdminInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder,
                            @Value("${app.admin.username}") String username,
                            @Value("${app.admin.password}") String password) {
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Переменные окружения ADMIN_USERNAME и ADMIN_PASSWORD не должны быть пустыми");
        }
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var existing = userRepository.findByUsername(username);
        if (existing.isPresent()) {
            if (existing.get().getRole() != Role.ADMIN) {
                // иначе приложение молча осталось бы без администратора
                throw new IllegalStateException("ADMIN_USERNAME='" + username
                        + "' уже занято учётной записью с ролью " + existing.get().getRole()
                        + ": укажите другое имя администратора");
            }
            return;
        }
        userRepository.save(new User(username, passwordEncoder.encode(password), Role.ADMIN, null));
        log.info("Создан администратор '{}'", username);
    }
}
