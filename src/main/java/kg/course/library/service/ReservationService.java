package kg.course.library.service;

import kg.course.library.config.AppProperties;
import kg.course.library.entity.Book;
import kg.course.library.entity.Isbn;
import kg.course.library.entity.Reader;
import kg.course.library.entity.Reservation;
import kg.course.library.entity.ReservationStatus;
import kg.course.library.repository.BookRepository;
import kg.course.library.repository.LoanRepository;
import kg.course.library.repository.ReaderRepository;
import kg.course.library.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * ЛР 10, задание 1: бронирование книг.
 * <ul>
 *   <li>бронь возможна, только если свободных экземпляров нет (с учётом закреплённых);</li>
 *   <li>у читателя не больше одной активной брони на книгу и не больше {@value #MAX_ACTIVE} всего;</li>
 *   <li>очередь — по времени создания; освободившийся экземпляр закрепляется за первым в очереди
 *       на {@code app.reservations.hold-days} дней, выдать его другому нельзя;</li>
 *   <li>о закреплении читатель получает уведомление в личную очередь WebSocket (после фиксации).</li>
 * </ul>
 * Все изменяющие методы блокируют строку книги ({@code SELECT … FOR NO KEY UPDATE}), как и выдача:
 * подсчёт свободных экземпляров и изменение очереди не перемешиваются с параллельной выдачей/возвратом.
 */
@Service
public class ReservationService {

    public static final int MAX_ACTIVE = 3;
    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    private final ReservationRepository reservations;
    private final BookRepository books;
    private final ReaderRepository readers;
    private final LoanRepository loans;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final int holdDays;

    public ReservationService(ReservationRepository reservations, BookRepository books, ReaderRepository readers,
                              LoanRepository loans, ApplicationEventPublisher events, Clock clock,
                              AppProperties properties) {
        this.reservations = reservations;
        this.books = books;
        this.readers = readers;
        this.loans = loans;
        this.events = events;
        this.clock = clock;
        this.holdDays = properties.reservations().holdDays();
    }

    /** POST /api/me/reservations: бронь текущего читателя (номер билета — из токена или сессии). */
    @PreAuthorize("hasRole('READER')")
    @Transactional
    public Reservation reserve(String cardNumber, Isbn isbn) {
        Book book = lockBook(isbn);
        Reader reader = readers.findForUpdate(cardNumber).orElseThrow(() ->
                new NotFoundException("Читатель с номером билета " + cardNumber + " не зарегистрирован"));
        if (loans.existsByReaderCardNumberAndBookIsbnAndReturnedOnIsNull(cardNumber, isbn)) {
            throw new ReservationException("Книга «" + book.getTitle() + "» уже у вас на руках");
        }
        if (reservations.findFirstByBookIsbnAndReaderCardNumberAndStatusIn(isbn, cardNumber,
                ReservationStatus.ACTIVE).isPresent()) {
            throw new ReservationException("У вас уже есть активная бронь на книгу «" + book.getTitle() + "»");
        }
        if (reservations.countByReaderCardNumberAndStatusIn(cardNumber, ReservationStatus.ACTIVE) >= MAX_ACTIVE) {
            throw new ReservationException("Нельзя иметь больше " + MAX_ACTIVE + " активных броней");
        }
        if (freeCopies(book) > 0) {
            throw new ReservationException("У книги «" + book.getTitle()
                    + "» есть свободные экземпляры — бронь не нужна, книгу выдаст библиотекарь");
        }
        Reservation saved = reservations.save(new Reservation(book, reader, Instant.now(clock)));
        log.info("Бронь №{}: {} → {}", saved.getId(), cardNumber, isbn.value());
        return saved;
    }

    /** Отмена своей брони. Чужая или несуществующая — 404 (не раскрываем чужие брони). */
    @PreAuthorize("hasRole('READER')")
    @Transactional
    public Reservation cancel(String cardNumber, long id) {
        Reservation reservation = reservations.findWithBookAndReaderById(id)
                .filter(r -> r.getReader().getCardNumber().equals(cardNumber))
                .orElseThrow(() -> new NotFoundException("Бронь №" + id + " не найдена"));
        Book book = lockBook(reservation.getBook().getIsbn());
        if (!reservation.getStatus().isActive()) {
            throw new ReservationException("Бронь №" + id + " уже не активна (" + reservation.getStatus() + ")");
        }
        boolean wasHeld = reservation.getStatus() == ReservationStatus.HELD;
        reservation.cancel();
        if (wasHeld) {
            // закреплённый экземпляр освободился — следующему в очереди
            assignFreeCopies(book, LocalDate.now(clock));
        }
        return reservation;
    }

    /**
     * Закрепляет свободные экземпляры за первыми в очереди. Вызывается внутри транзакции,
     * которая уже держит блокировку строки книги: возврат, отмена закреплённой брони, снятие
     * истёкших закреплений.
     */
    @Transactional
    public List<Reservation> assignFreeCopies(Book book, LocalDate today) {
        List<Reservation> held = new ArrayList<>();
        long free = freeCopies(book);
        while (free > 0) {
            var next = reservations.findFirstByBookIsbnAndStatusOrderByCreatedAtAscIdAsc(
                    book.getIsbn(), ReservationStatus.WAITING);
            if (next.isEmpty()) {
                break;
            }
            Reservation reservation = next.get();
            // «на 3 дня» = день закрепления и ещё два: D, D+1, D+2 включительно; снимается в ночь на D+3
            reservation.hold(today.plusDays(holdDays - 1L));
            reservations.saveAndFlush(reservation);
            held.add(reservation);
            events.publishEvent(new ReservationHeldEvent(reservation.getId(), book.getIsbn().value(),
                    book.getTitle(), reservation.getReader().getCardNumber(), reservation.getHeldUntil()));
            log.info("Книга {} закреплена за {} до {}", book.getIsbn().value(),
                    reservation.getReader().getCardNumber(), reservation.getHeldUntil());
            free--;
        }
        return held;
    }

    /** Изменилось число экземпляров книги (её правка): новые свободные — первым в очереди. */
    @Transactional
    public List<Reservation> assignFreeCopies(Book book) {
        return assignFreeCopies(book, LocalDate.now(clock));
    }

    /** Закреплённые экземпляры книги (их нельзя убрать правкой числа экземпляров). */
    @Transactional(readOnly = true)
    public long heldCount(Isbn isbn) {
        return reservations.countByBookIsbnAndStatus(isbn, ReservationStatus.HELD);
    }

    /** Есть ли у книги активные брони (удалять такую книгу нельзя). */
    @Transactional(readOnly = true)
    public boolean hasActive(Isbn isbn) {
        return !reservations.findByBookIsbnAndStatusInOrderByCreatedAtAscIdAsc(isbn, ReservationStatus.ACTIVE).isEmpty();
    }

    /** Свободно = экземпляры − на руках − закреплённые за очередью. */
    @Transactional(readOnly = true)
    public long freeCopies(Book book) {
        return book.getCopies()
                - loans.countByBookIsbnAndReturnedOnIsNull(book.getIsbn())
                - reservations.countByBookIsbnAndStatus(book.getIsbn(), ReservationStatus.HELD);
    }

    /** Сколько экземпляров книги закреплено за другими читателями (правило выдачи). */
    @Transactional(readOnly = true)
    public long heldForOthers(Isbn isbn, String cardNumber) {
        return reservations.countByBookIsbnAndStatusAndReaderCardNumberNot(isbn, ReservationStatus.HELD, cardNumber);
    }

    /** Книга выдана читателю — его активная бронь на неё выполнена. */
    @Transactional
    public void fulfill(Isbn isbn, String cardNumber) {
        reservations.findFirstByBookIsbnAndReaderCardNumberAndStatusIn(isbn, cardNumber, ReservationStatus.ACTIVE)
                .ifPresent(Reservation::fulfill);
    }

    /**
     * Ежедневная задача: закрепления, последний день которых прошёл ({@code heldUntil < today}),
     * снимаются, экземпляр уходит следующему в очереди. Возвращает число снятых закреплений.
     */
    @Transactional
    public int expireHolds(LocalDate today) {
        List<Reservation> expired = reservations.findByStatusAndHeldUntilBeforeOrderByIdAsc(
                ReservationStatus.HELD, today);
        for (Reservation reservation : expired) {
            Book book = lockBook(reservation.getBook().getIsbn());
            reservation.expire();
            reservations.saveAndFlush(reservation);
            assignFreeCopies(book, today);
        }
        if (!expired.isEmpty()) {
            log.info("Снято истёкших закреплений: {}", expired.size());
        }
        return expired.size();
    }

    @Transactional(readOnly = true)
    public List<Reservation> reservationsOf(String cardNumber) {
        return reservations.findByReaderCardNumberOrderByCreatedAtDescIdDesc(cardNumber);
    }

    /** Очередь книги для библиотекаря (активные брони по порядку). */
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @Transactional(readOnly = true)
    public List<Reservation> queue(Isbn isbn) {
        books.findByIsbn(isbn).orElseThrow(() ->
                new NotFoundException("Книга с ISBN " + isbn.value() + " не найдена в каталоге"));
        return reservations.findByBookIsbnAndStatusInOrderByCreatedAtAscIdAsc(isbn, ReservationStatus.ACTIVE);
    }

    /** Очереди всех книг. */
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @Transactional(readOnly = true)
    public List<Reservation> allQueues() {
        return reservations.findByStatusInOrderByBookIsbnAscCreatedAtAscIdAsc(ReservationStatus.ACTIVE);
    }

    /** Место в очереди (с 1) для ожидающей брони, иначе {@code null}. */
    @Transactional(readOnly = true)
    public Integer positionOf(Reservation reservation) {
        if (reservation.getStatus() != ReservationStatus.WAITING) {
            return null;
        }
        return (int) reservations.countAhead(reservation.getBook().getIsbn(), ReservationStatus.WAITING,
                reservation.getCreatedAt(), reservation.getId()) + 1;
    }

    private Book lockBook(Isbn isbn) {
        return books.findByIsbnForUpdate(isbn).orElseThrow(() ->
                new NotFoundException("Книга с ISBN " + (isbn != null ? isbn.value() : "null") + " не найдена в каталоге"));
    }
}
