package kg.course.library.service;

import kg.course.library.ReaderCategory;
import kg.course.library.entity.Reader;
import kg.course.library.entity.Role;
import kg.course.library.entity.User;
import kg.course.library.repository.ReaderRepository;
import kg.course.library.repository.UserRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Регистрация и вход (ЛР 6, задания 2–3).
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final ReaderRepository readerRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       ReaderRepository readerRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.readerRepository = readerRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    /**
     * Задание 2: читатель с автономером билета + пользователь READER в одной транзакции.
     * Ошибка на любом шаге откатывает обе вставки. Занятое имя — 409.
     */
    @Transactional
    public User registerReader(String username, String password, String fullName, ReaderCategory category) {
        requireFreeUsername(username);
        Reader reader = readerRepository.save(new Reader(nextFreeCardNumber(), fullName, category));
        return userRepository.save(new User(username, passwordEncoder.encode(password), Role.READER, reader));
    }

    /** Задание 2: библиотекаря создаёт только администратор (URL-правило + защита метода). */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public User createLibrarian(String username, String password) {
        requireFreeUsername(username);
        return userRepository.save(new User(username, passwordEncoder.encode(password), Role.LIBRARIAN, null));
    }

    /**
     * Задание 3: проверка через AuthenticationManager. Неверное имя и неверный пароль
     * дают одно и то же BadCredentialsException → одинаковый ответ 401.
     */
    @Transactional(readOnly = true)
    public TokenPair login(String username, String password) {
        authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username, password));
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BadCredentialsException("Неверное имя пользователя или пароль"));
        return new TokenPair(jwtService.issueAccessToken(user), "Bearer", jwtService.accessTtlSeconds());
    }

    private void requireFreeUsername(String username) {
        if (userRepository.existsByUsername(username)) {
            throw new IllegalStateException("Имя пользователя " + username + " уже занято");
        }
    }

    /** Номер билета R-00001…R-99999 из последовательности; занятые вручную номера пропускаются. */
    private String nextFreeCardNumber() {
        while (true) {
            long next = readerRepository.nextCardSequence();
            if (next > 99_999) {
                throw new IllegalStateException("Закончились номера читательских билетов");
            }
            String cardNumber = "R-%05d".formatted(next);
            if (!readerRepository.existsById(cardNumber)) {
                return cardNumber;
            }
        }
    }
}
