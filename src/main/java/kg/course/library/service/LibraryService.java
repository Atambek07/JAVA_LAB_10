package kg.course.library.service;

import kg.course.library.entity.AuditAction;
import kg.course.library.entity.Isbn;

import kg.course.library.entity.Author;
import kg.course.library.entity.Book;
import kg.course.library.entity.Loan;
import kg.course.library.entity.Reader;
import kg.course.library.repository.AuthorRepository;
import kg.course.library.repository.BookRepository;
import kg.course.library.repository.BookSpecifications;
import kg.course.library.repository.LoanSpecifications;
import kg.course.library.repository.LoanRepository;
import kg.course.library.repository.ReaderRepository;
import kg.course.library.service.LoanEvent;
import kg.course.library.service.LoanMetrics;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Сервисный слой «Библиотека» — заменяет in-memory класс {@code Library}
 * лабораторной работы № 3. Вся бизнес-логика выполняется поверх PostgreSQL
 * (Spring Data JPA).
 * <p>
 * Методы, изменяющие данные, помечены {@code @Transactional}; методы чтения —
 * {@code @Transactional(readOnly = true)}. Шесть проверок при выдаче книги
 * сохраняются в порядке лабораторной работы № 2:
 * <ol>
 *   <li>читатель существует;</li>
 *   <li>книга существует;</li>
 *   <li>нет просроченных выдач;</li>
 *   <li>лимит категории не превышен;</li>
 *   <li>есть свободные экземпляры (ЛР 10: без закреплённых за очередью броней);</li>
 *   <li>ЛР 10: нет неоплаченных штрафов (проверяется сразу после просрочки).</li>
 * </ol>
 * </p>
 */
@Service
public class LibraryService {

    /** ЛР 6, задание 5: изменять данные могут только библиотекарь и администратор. */
    private static final String STAFF = "hasAnyRole('LIBRARIAN', 'ADMIN')";

    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final ReaderRepository readerRepository;
    private final LoanRepository loanRepository;
    /** ЛР 8, задание 7: события выдачи/возврата для WebSocket (рассылаются после фиксации). */
    private final ApplicationEventPublisher events;
    /** ЛР 9, задание 6: счётчики выдач и отказов. */
    private final LoanMetrics metrics;
    /** ЛР 10, задание 1: очередь броней и закрепления. */
    private final ReservationService reservations;
    /** ЛР 10, задание 2: штрафы за просрочку. */
    private final FineService fines;
    /** ЛР 10, задание 3: журнал действий (в той же транзакции). */
    private final AuditService audit;

    public LibraryService(BookRepository bookRepository,
                          AuthorRepository authorRepository,
                          ReaderRepository readerRepository,
                          LoanRepository loanRepository,
                          ApplicationEventPublisher events,
                          LoanMetrics metrics,
                          ReservationService reservations,
                          FineService fines,
                          AuditService audit) {
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.readerRepository = readerRepository;
        this.loanRepository = loanRepository;
        this.events = events;
        this.metrics = metrics;
        this.reservations = reservations;
        this.fines = fines;
        this.audit = audit;
    }

    // ------------------------------------------------------------------
    // Книги
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Book> findAllBooks() {
        return bookRepository.findAllByOrderByTitleAsc();
    }

    @Transactional(readOnly = true)
    public List<Book> searchByTitle(String fragment) {
        return bookRepository.findByTitleContainingIgnoreCaseOrderByTitleAsc(fragment);
    }

    /**
     * Постраничная выборка всех книг (Задание 1). Авторы подгружаются одним
     * запросом (@EntityGraph в репозитории) — N+1 не возникает.
     */
    @Transactional(readOnly = true)
    public Page<Book> findBooks(Pageable pageable) {
        return bookRepository.findAll(pageable);
    }

    /**
     * Поиск книг по спецификации (Задание 2). Спецификация комбинирует
     * фильтры по названию, автору, диапазону года и наличию свободных
     * экземпляров; отсутствующие параметры не участвуют в фильтрации.
     */
    @Transactional(readOnly = true)
    public Page<Book> searchBooks(String title, String author, Integer yearFrom, Integer yearTo,
                                  Boolean available, Pageable pageable) {
        return bookRepository.findAll(BookSpecifications.search(title, author, yearFrom, yearTo, available), pageable);
    }

    /** GET /api/books?q= — фрагмент названия (ЛР 10: спецификация строится в сервисе, не в контроллере). */
    @Transactional(readOnly = true)
    public Page<Book> searchBooksByTitle(String fragment, Pageable pageable) {
        return bookRepository.findAll(BookSpecifications.hasTitle(fragment), pageable);
    }

    /**
     * ЛР 8, задание 2: каталог веб-интерфейса — название и автор содержат строки
     * (пустые параметры не участвуют), постранично.
     */
    @Transactional(readOnly = true)
    public Page<Book> searchCatalog(String title, String author, Pageable pageable) {
        return bookRepository.findAll(
                Specification.where(BookSpecifications.hasTitle(title))
                        .and(BookSpecifications.authorContains(author)),
                pageable);
    }

    /** Поиск выдач по спецификации (Задание 3). */
    @Transactional(readOnly = true)
    public Page<Loan> searchLoans(String cardNumber, String status, LocalDate from, LocalDate to,
                                  LocalDate today, Pageable pageable) {
        return loanRepository.findAll(LoanSpecifications.search(cardNumber, status, from, to, today), pageable);
    }

    /**
     * Обновление книги (Задание 4, PUT /api/books/{isbn}).
     * <p>
     * Оптимистическая блокировка: если {@code version} запроса не совпадает с
     * текущей версией книги, выбрасывается {@link ObjectOptimisticLockingFailureException}
     * (обрабатывается как 409 Conflict). Также запрещено уменьшать количество
     * экземпляров ниже числа активных выдач (409 Conflict).
     * </p>
     */
    @PreAuthorize(STAFF)
    @Transactional
    public Book updateBook(Isbn isbn, String title, int year, int copies, Integer version) {
        Book book = getBook(isbn);

        if (!Objects.equals(book.getVersion(), version)) {
            throw new ObjectOptimisticLockingFailureException(Book.class, isbn.value());
        }

        long activeLoans = loanRepository.countByBookIsbnAndReturnedOnIsNull(isbn);
        if (copies < activeLoans) {
            throw new BookUnavailableException(
                    "Нельзя уменьшить количество экземпляров книги \"" + book.getTitle()
                            + "\" до " + copies + ": сейчас на руках " + activeLoans);
        }
        // ЛР 10: закреплённые за очередью экземпляры тоже заняты
        long held = reservations.heldCount(isbn);
        if (copies < activeLoans + held) {
            throw new BookUnavailableException(
                    "Нельзя уменьшить количество экземпляров книги \"" + book.getTitle()
                            + "\" до " + copies + ": на руках " + activeLoans + ", закреплено за бронями " + held);
        }

        book.setTitle(title);
        book.setYear(year);
        book.setCopies(copies);
        Book saved = bookRepository.save(book);
        // ЛР 10: добавленные экземпляры сразу уходят ожидающим в очереди, а не первому без брони
        reservations.assignFreeCopies(saved);
        audit.record(AuditAction.BOOK_UPDATED, "BOOK", isbn.value(),
                "Книга «" + title + "»: год " + year + ", экземпляров " + copies);
        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<Book> findBook(Isbn isbn) {
        return bookRepository.findByIsbn(isbn);
    }

    @Transactional(readOnly = true)
    public Book getBook(Isbn isbn) {
        return findBook(isbn).orElseThrow(() ->
                new NotFoundException("Книга с ISBN " + (isbn != null ? isbn.value() : "null") + " не найдена в каталоге"));
    }

    @Transactional(readOnly = true)
    public int totalCopies(Isbn isbn) {
        return getBook(isbn).getCopies();
    }

    /** Свободные экземпляры: всего − на руках − закреплённые за читателями из очереди (ЛР 10). */
    @Transactional(readOnly = true)
    public int availableCopies(Isbn isbn) {
        return (int) reservations.freeCopies(getBook(isbn));
    }

    /**
     * Добавление книги в одной транзакции. Автор, уже существующий в базе,
     * не создаётся повторно: сначала выполняется поиск по имени.
     */
    @PreAuthorize(STAFF)
    @Transactional
    public Book addBook(Book book) {
        Set<Author> resolvedAuthors = new LinkedHashSet<>();
        for (Author author : book.getAuthors()) {
            Author resolved = authorRepository.findByName(author.getName())
                    .orElseGet(() -> authorRepository.save(new Author(author.getName())));
            resolvedAuthors.add(resolved);
        }
        book.setAuthors(resolvedAuthors);
        Book saved = bookRepository.save(book);
        audit.record(AuditAction.BOOK_CREATED, "BOOK", saved.getIsbn().value(),
                "Добавлена книга «" + saved.getTitle() + "», экземпляров " + saved.getCopies());
        return saved;
    }

    /**
     * Удаление книги. При активных выдачах — {@link IllegalStateException} (409);
     * иначе удаляются прошлые (возвращённые) выдачи и сама книга.
     */
    @PreAuthorize(STAFF)
    @Transactional
    public void removeBook(Isbn isbn) {
        Book book = getBook(isbn);

        if (loanRepository.existsByBookIsbnAndReturnedOnIsNull(isbn)) {
            throw new IllegalStateException(
                    "Нельзя удалить книгу \"" + book.getTitle() + "\" (ISBN " + isbn.value() + "): есть активные выдачи");
        }
        // ЛР 10: брони не удаляются молча вместе с книгой — читатель ждёт её или уже получил уведомление
        if (reservations.hasActive(isbn)) {
            throw new IllegalStateException(
                    "Нельзя удалить книгу \"" + book.getTitle() + "\" (ISBN " + isbn.value() + "): есть активные брони");
        }

        loanRepository.deleteByBookIsbn(isbn);
        bookRepository.delete(book);
        audit.record(AuditAction.BOOK_DELETED, "BOOK", isbn.value(), "Удалена книга «" + book.getTitle() + "»");
    }

    // ------------------------------------------------------------------
    // Читатели
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Reader> findAllReaders() {
        return readerRepository.findAll(org.springframework.data.domain.Sort.by("cardNumber"));
    }

    @Transactional(readOnly = true)
    public Optional<Reader> findReader(String cardNumber) {
        return readerRepository.findById(cardNumber);
    }

    @Transactional(readOnly = true)
    public Reader getReader(String cardNumber) {
        return findReader(cardNumber).orElseThrow(() ->
                new NotFoundException("Читатель с номером билета " + cardNumber + " не зарегистрирован"));
    }

    @PreAuthorize(STAFF)
    @Transactional
    public Reader registerReader(Reader reader) {
        return readerRepository.save(reader);
    }

    // ------------------------------------------------------------------
    // Выдачи
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Loan> findAllLoans() {
        return loanRepository.findAllOrdered();
    }

    @Transactional(readOnly = true)
    public Loan getLoan(long id) {
        return loanRepository.findLoanById(id).orElseThrow(() ->
                new NotFoundException("Выдача с номером " + id + " не найдена"));
    }

    @Transactional(readOnly = true)
    public List<Loan> overdueLoans(LocalDate today) {
        return loanRepository.findByReturnedOnIsNullAndDueOnBeforeOrderByDueOnAsc(today);
    }

    @Transactional(readOnly = true)
    public List<Loan> activeLoans(String cardNumber) {
        return loanRepository.findByReaderCardNumberAndReturnedOnIsNull(cardNumber);
    }

    /** ЛР 6: все выдачи читателя, новые сверху (GET /api/me/loans). */
    @Transactional(readOnly = true)
    public List<Loan> loansOfReader(String cardNumber) {
        return loanRepository.findByReaderCardNumberOrderByIssuedOnDescIdDesc(cardNumber);
    }

    /**
     * ЛР 8, доп. задание: активные выдачи со сроком {@code dueOn}. Без @PreAuthorize: вызывается
     * задачей по расписанию, у которой нет SecurityContext.
     */
    @Transactional(readOnly = true)
    public List<Loan> loansDueOn(LocalDate dueOn) {
        return loanRepository.findByReturnedOnIsNullAndDueOn(dueOn);
    }

    /** ЛР 8: все активные выдачи (таблица страницы /loans). */
    @Transactional(readOnly = true)
    public List<Loan> allActiveLoans() {
        return loanRepository.findByReturnedOnIsNullOrderByDueOnAscIdAsc();
    }

    /** Выдача книги читателю (шесть проверок, одна транзакция). */
    @PreAuthorize(STAFF)
    @Transactional
    public Loan issueBook(String cardNumber, Isbn isbn, LocalDate date) {
        Reader reader = getReader(cardNumber);
        Book book = lockBook(isbn);
        return issueValidated(reader, book, date);
    }

    /**
     * Пакетная выдача книг: все выдачи выполняются в ОДНОЙ транзакции.
     * Если выдача хотя бы одной книги невозможна, ни одна не сохраняется
     * (транзакция откатывается полностью).
     */
    @PreAuthorize(STAFF)
    @Transactional
    public List<Loan> issueBooksBatch(String cardNumber, List<Isbn> isbns, LocalDate date) {
        Reader reader = getReader(cardNumber);
        List<Loan> issued = new ArrayList<>();
        for (Isbn isbn : isbns) {
            Book book = lockBook(isbn);
            issued.add(issueValidated(reader, book, date));
        }
        return issued;
    }

    /**
     * ЛР 7, задание 3: книга под пессимистической блокировкой строки. Без неё две
     * параллельные выдачи последнего экземпляра обе видели «0 на руках» и обе
     * проходили проверку — тест LastCopyRaceTest получал 2 выдачи на 1 экземпляр.
     */
    private Book lockBook(Isbn isbn) {
        return bookRepository.findByIsbnForUpdate(isbn).orElseThrow(() ->
                new NotFoundException("Книга с ISBN " + (isbn != null ? isbn.value() : "null") + " не найдена в каталоге"));
    }

    /** Возврат книги читателем. */
    @PreAuthorize(STAFF)
    @Transactional
    public Loan returnBook(long id, LocalDate date) {
        Loan loan = getLoan(id);
        // ЛР 10: блокировка строки книги — закрепление за очередью не смешивается с параллельной выдачей
        Book book = lockBook(loan.getBook().getIsbn());
        // saveAndFlush: при параллельном возврате той же выдачи конфликт версии (409) — раньше вставки штрафа
        Loan returned = loanRepository.saveAndFlush(loan.markReturned(date));
        // ЛР 10, задание 2: возврат позже срока — штраф в той же транзакции
        var fine = fines.accrueIfLate(returned, date);
        audit.record(AuditAction.LOAN_RETURNED, "LOAN", returned.getId(),
                "Возврат «" + book.getTitle() + "» читателем " + returned.getReader().getCardNumber()
                        + fine.map(f -> ", штраф " + f.getAmount() + " сом за " + f.getDaysOverdue() + " дн.").orElse(""));
        // задание 1: освободившийся экземпляр — первому в очереди броней
        reservations.assignFreeCopies(book, date);
        events.publishEvent(new LoanEvent(LoanEvent.Type.RETURNED, returned.getId(),
                returned.getBook().getIsbn().value(), returned.getBook().getTitle(), returned.getReader().getCardNumber()));
        return returned;
    }

    // ------------------------------------------------------------------
    // Внутренняя логика: шесть проверок
    // ------------------------------------------------------------------

    /**
     * Единая точка выполнения пяти бизнес-проверок при выдаче. Работает как
     * внутри обычной выдачи, так и внутри пакетной (loop в одной транзакции).
     */
    private Loan issueValidated(Reader reader, Book book, LocalDate date) {
        String cardNumber = reader.getCardNumber();

        // Проверка 3: нет просроченных выдач
        if (loanRepository.existsByReaderCardNumberAndReturnedOnIsNullAndDueOnBefore(cardNumber, date)) {
            metrics.rejected("overdue");
            throw new OverdueException("У читателя " + cardNumber + " есть просроченные выдачи на дату " + date);
        }

        // ЛР 10, задание 2 — шестое правило: неоплаченные штрафы (проверяется сразу после просрочки:
        // оба правила о долгах читателя, сообщение о них важнее, чем о лимите или экземплярах)
        if (fines.hasUnpaid(cardNumber)) {
            metrics.rejected("unpaid_fines");
            throw new UnpaidFinesException("У читателя " + cardNumber
                    + " есть неоплаченные штрафы — выдача невозможна до оплаты");
        }

        // Проверка 4: лимит категории
        if (loanRepository.countByReaderCardNumberAndReturnedOnIsNull(cardNumber) >= reader.getCategory().maxBooks()) {
            metrics.rejected("limit");
            throw new LimitExceededException(
                    "Превышен лимит книг на руках (" + reader.getCategory().maxBooks() + ") для читателя " + cardNumber);
        }

        // Проверка 5: есть свободные экземпляры. ЛР 10: экземпляры, закреплённые за другими
        // читателями из очереди броней, выдать нельзя; свой закреплённый — можно.
        long onLoan = loanRepository.countByBookIsbnAndReturnedOnIsNull(book.getIsbn());
        long heldForOthers = reservations.heldForOthers(book.getIsbn(), cardNumber);
        if (onLoan + heldForOthers >= book.getCopies()) {
            metrics.rejected("no_copies");
            throw new BookUnavailableException(heldForOthers > 0
                    ? "Свободные экземпляры книги «" + book.getTitle() + "» закреплены за читателями из очереди броней"
                    : "Нет свободных экземпляров книги «" + book.getTitle() + "»");
        }

        LocalDate dueOn = reader.getCategory().dueDate(date);
        Loan loan = loanRepository.save(new Loan(book, reader, date, dueOn, null));
        metrics.issued(reader.getCategory());
        audit.record(AuditAction.LOAN_ISSUED, "LOAN", loan.getId(),
                "Выдача «" + book.getTitle() + "» читателю " + cardNumber + " до " + dueOn);
        // ЛР 10: активная бронь читателя на эту книгу выполнена
        reservations.fulfill(book.getIsbn(), cardNumber);
        events.publishEvent(new LoanEvent(LoanEvent.Type.ISSUED, loan.getId(),
                book.getIsbn().value(), book.getTitle(), cardNumber));
        return loan;
    }
}
