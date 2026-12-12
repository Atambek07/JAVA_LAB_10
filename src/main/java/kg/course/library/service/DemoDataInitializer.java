package kg.course.library.service;

import kg.course.library.config.AppProperties;
import kg.course.library.entity.Book;
import kg.course.library.entity.Isbn;
import kg.course.library.entity.Loan;
import kg.course.library.entity.ReaderCategory;
import kg.course.library.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Профиль demo (живой стенд): готовые учётки и книга без свободных экземпляров, чтобы бронирование
 * можно было проверить сразу после входа под {@code reader}.
 * <ul>
 *   <li>{@code librarian} — библиотекарь, {@code reader} и {@code reader2} — читатели; пароль — DEMO_PASSWORD;</li>
 *   <li>«Чистый код» (1 экземпляр) выдан {@code reader2}.</li>
 * </ul>
 * При старте и по расписанию состояние восстанавливается: недостающее создаётся, свободный экземпляр
 * снова выдаётся {@code reader2}. Выдача, срок которой подходит, возвращается заранее, чтобы у держателя
 * не копились просрочки и штрафы. Если экземпляр закреплён за бронью, он остаётся за ней.
 */
@Component
@Profile("demo")
public class DemoDataInitializer implements ApplicationRunner {

    static final String LIBRARIAN = "librarian";
    static final String READER = "reader";
    static final String HOLDER = "reader2";
    static final Isbn BOOK = new Isbn("9780132350884");

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final AuthService authService;
    private final LibraryService libraryService;
    private final UserRepository userRepository;
    private final Clock clock;
    private final String password;

    public DemoDataInitializer(AuthService authService, LibraryService libraryService,
                               UserRepository userRepository, Clock clock, AppProperties properties) {
        if (properties.demo() == null) {
            throw new IllegalStateException("профиль demo включён, но app.demo не задан: задайте DEMO_PASSWORD");
        }
        this.authService = authService;
        this.libraryService = libraryService;
        this.userRepository = userRepository;
        this.clock = clock;
        this.password = properties.demo().password();
    }

    @Override
    public void run(ApplicationArguments args) {
        restore();
    }

    @Scheduled(cron = "${app.demo.restore-cron}")
    public void restore() {
        // сервисы защищены @PreAuthorize: действуем от имени системы (так же пишется в журнал)
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(AuditService.SYSTEM, null,
                AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        SecurityContextHolder.setContext(context);
        try {
            ensureAccounts();
            ensureBookIssuedToHolder();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void ensureAccounts() {
        if (userRepository.findByUsername(LIBRARIAN).isEmpty()) {
            authService.createLibrarian(LIBRARIAN, password);
            log.info("Демо: создан библиотекарь '{}'", LIBRARIAN);
        }
        if (userRepository.findByUsername(READER).isEmpty()) {
            authService.registerReader(READER, password, "Читатель Демо", ReaderCategory.STUDENT);
            log.info("Демо: создан читатель '{}'", READER);
        }
        if (userRepository.findByUsername(HOLDER).isEmpty()) {
            authService.registerReader(HOLDER, password, "Держатель Демо", ReaderCategory.TEACHER);
            log.info("Демо: создан читатель '{}'", HOLDER);
        }
    }

    private void ensureBookIssuedToHolder() {
        if (libraryService.findBook(BOOK).isEmpty()) {
            libraryService.addBook(new Book(BOOK, "Чистый код", List.of("Роберт Мартин"), 2008, 1));
            log.info("Демо: добавлена книга {}", BOOK);
        }
        String card = authService.cardNumberOf(HOLDER)
                .orElseThrow(() -> new IllegalStateException("у демо-читателя " + HOLDER + " нет билета"));
        LocalDate today = LocalDate.now(clock);

        Optional<Loan> loan = libraryService.activeLoans(card).stream()
                .filter(l -> l.getBook().getIsbn().equals(BOOK))
                .findFirst();
        if (loan.isPresent() && !loan.get().getDueOn().isAfter(today.plusDays(1))) {
            // возврат до срока: без штрафа; экземпляр уйдёт первому в очереди броней, если она есть
            libraryService.returnBook(loan.get().getId(), today);
            loan = Optional.empty();
        }
        if (loan.isEmpty() && libraryService.availableCopies(BOOK) > 0) {
            try {
                libraryService.issueBook(card, BOOK, today);
                log.info("Демо: книга {} выдана {}", BOOK, HOLDER);
            } catch (LibraryException e) {
                // например, экземпляр закреплён за бронью: так и должно быть, повторим в следующий раз
                log.info("Демо: книга {} не выдана {}: {}", BOOK, HOLDER, e.getMessage());
            }
        }
    }
}
