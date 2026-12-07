package kg.course.library.service;

import kg.course.library.config.TestAppProperties;
import kg.course.library.entity.Book;
import kg.course.library.entity.Isbn;
import kg.course.library.entity.Reader;
import kg.course.library.entity.ReaderCategory;
import kg.course.library.entity.Reservation;
import kg.course.library.entity.ReservationStatus;
import kg.course.library.repository.BookRepository;
import kg.course.library.repository.LoanRepository;
import kg.course.library.repository.ReaderRepository;
import kg.course.library.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ЛР 10, задание 1: правила бронирования (модульные тесты, репозитории — заглушки). */
class ReservationServiceTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 7);
    static final Isbn ISBN = new Isbn("9785170906302");
    static final String CARD = "R-00002";

    private final ReservationRepository reservations = mock(ReservationRepository.class);
    private final BookRepository books = mock(BookRepository.class);
    private final ReaderRepository readers = mock(ReaderRepository.class);
    private final LoanRepository loans = mock(LoanRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final Clock clock = Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    private final ReservationService service = new ReservationService(reservations, books, readers, loans, events,
            clock, TestAppProperties.defaults());

    private final Book book = new Book(ISBN, "Война и мир", List.of("Л. Н. Толстой"), 2015, 1);
    private final Reader reader = new Reader(CARD, "Алексей Смирнов", ReaderCategory.GUEST);

    @BeforeEach
    void setUp() {
        when(books.findByIsbnForUpdate(ISBN)).thenReturn(Optional.of(book));
        when(books.findByIsbn(ISBN)).thenReturn(Optional.of(book));
        when(readers.findForUpdate(CARD)).thenReturn(Optional.of(reader));
        when(reservations.save(any(Reservation.class))).thenAnswer(call -> call.getArgument(0));
        when(reservations.saveAndFlush(any(Reservation.class))).thenAnswer(call -> call.getArgument(0));
    }

    /** Единственный экземпляр на руках — свободных нет. */
    private void allCopiesOnLoan() {
        when(loans.countByBookIsbnAndReturnedOnIsNull(ISBN)).thenReturn(1L);
    }

    @Test
    void reserve_whenNoFreeCopies_createsWaitingReservation() {
        allCopiesOnLoan();

        Reservation r = service.reserve(CARD, ISBN);

        assertThat(r.getStatus()).isEqualTo(ReservationStatus.WAITING);
        assertThat(r.getCreatedAt()).isEqualTo(Instant.now(clock));
        assertThat(r.getReader()).isEqualTo(reader);
        verify(reservations).save(any(Reservation.class));
    }

    @Test
    void reserve_whenFreeCopyExists_conflict() {
        when(loans.countByBookIsbnAndReturnedOnIsNull(ISBN)).thenReturn(0L);

        assertThatThrownBy(() -> service.reserve(CARD, ISBN))
                .isInstanceOf(ReservationException.class)
                .hasMessageContaining("есть свободные экземпляры");
        verify(reservations, never()).save(any());
    }

    @Test
    void reserve_whenOnlyCopyHeldForSomeoneElse_allowed() {
        when(reservations.countByBookIsbnAndStatus(ISBN, ReservationStatus.HELD)).thenReturn(1L);

        assertThat(service.reserve(CARD, ISBN).getStatus()).isEqualTo(ReservationStatus.WAITING);
    }

    @Test
    void reserve_secondActiveForSameBook_conflict() {
        allCopiesOnLoan();
        when(reservations.findFirstByBookIsbnAndReaderCardNumberAndStatusIn(ISBN, CARD, ReservationStatus.ACTIVE))
                .thenReturn(Optional.of(new Reservation(book, reader, Instant.now(clock))));

        assertThatThrownBy(() -> service.reserve(CARD, ISBN))
                .isInstanceOf(ReservationException.class)
                .hasMessageContaining("уже есть активная бронь");
    }

    @Test
    void reserve_moreThanThreeActive_conflict() {
        allCopiesOnLoan();
        when(reservations.countByReaderCardNumberAndStatusIn(CARD, ReservationStatus.ACTIVE)).thenReturn(3L);

        assertThatThrownBy(() -> service.reserve(CARD, ISBN))
                .isInstanceOf(ReservationException.class)
                .hasMessageContaining("больше 3 активных броней");
    }

    @Test
    void reserve_bookAlreadyOnLoanToReader_conflict() {
        allCopiesOnLoan();
        when(loans.existsByReaderCardNumberAndBookIsbnAndReturnedOnIsNull(CARD, ISBN)).thenReturn(true);

        assertThatThrownBy(() -> service.reserve(CARD, ISBN))
                .isInstanceOf(ReservationException.class)
                .hasMessageContaining("уже у вас на руках");
    }

    @Test
    void reserve_unknownBook_notFound() {
        Isbn unknown = new Isbn("9780000000002");
        when(books.findByIsbnForUpdate(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.reserve(CARD, unknown)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void assignFreeCopies_holdsFirstInQueueForThreeDays_andPublishesEvent() {
        Reservation first = new Reservation(book, reader, Instant.now(clock));
        when(reservations.findFirstByBookIsbnAndStatusOrderByCreatedAtAscIdAsc(ISBN, ReservationStatus.WAITING))
                .thenReturn(Optional.of(first)).thenReturn(Optional.empty());

        List<Reservation> held = service.assignFreeCopies(book, TODAY);

        assertThat(held).containsExactly(first);
        assertThat(first.getStatus()).isEqualTo(ReservationStatus.HELD);
        assertThat(first.getHeldUntil()).isEqualTo(TODAY.plusDays(2));
        verify(events).publishEvent(any(ReservationHeldEvent.class));
    }

    @Test
    void assignFreeCopies_noFreeCopy_queueUntouched() {
        allCopiesOnLoan();

        assertThat(service.assignFreeCopies(book, TODAY)).isEmpty();
        verify(reservations, never()).findFirstByBookIsbnAndStatusOrderByCreatedAtAscIdAsc(any(), any());
    }

    @Test
    void cancel_foreignReservation_notFound() {
        Reader other = new Reader("R-00003", "Иван Петров", ReaderCategory.TEACHER);
        when(reservations.findWithBookAndReaderById(5L)).thenReturn(Optional.of(new Reservation(book, other, Instant.now(clock))));

        assertThatThrownBy(() -> service.cancel(CARD, 5L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void cancel_heldReservation_passesCopyToNextInQueue() {
        Reservation mine = new Reservation(book, reader, Instant.now(clock));
        mine.hold(TODAY.plusDays(1));
        Reader next = new Reader("R-00003", "Иван Петров", ReaderCategory.TEACHER);
        Reservation waiting = new Reservation(book, next, Instant.now(clock));
        when(reservations.findWithBookAndReaderById(1L)).thenReturn(Optional.of(mine));
        when(reservations.findFirstByBookIsbnAndStatusOrderByCreatedAtAscIdAsc(ISBN, ReservationStatus.WAITING))
                .thenReturn(Optional.of(waiting)).thenReturn(Optional.empty());

        service.cancel(CARD, 1L);

        assertThat(mine.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(waiting.getStatus()).isEqualTo(ReservationStatus.HELD);
    }

    @Test
    void cancel_alreadyFulfilled_conflict() {
        Reservation done = new Reservation(book, reader, Instant.now(clock));
        done.fulfill();
        when(reservations.findWithBookAndReaderById(2L)).thenReturn(Optional.of(done));

        assertThatThrownBy(() -> service.cancel(CARD, 2L)).isInstanceOf(ReservationException.class);
    }

    @Test
    void expireHolds_expiresAndHoldsNext() {
        Reservation stale = new Reservation(book, reader, Instant.now(clock));
        stale.hold(TODAY.minusDays(1));
        Reader next = new Reader("R-00003", "Иван Петров", ReaderCategory.TEACHER);
        Reservation waiting = new Reservation(book, next, Instant.now(clock));
        when(reservations.findByStatusAndHeldUntilBeforeOrderByIdAsc(ReservationStatus.HELD, TODAY))
                .thenReturn(List.of(stale));
        when(reservations.findFirstByBookIsbnAndStatusOrderByCreatedAtAscIdAsc(ISBN, ReservationStatus.WAITING))
                .thenReturn(Optional.of(waiting)).thenReturn(Optional.empty());

        assertThat(service.expireHolds(TODAY)).isEqualTo(1);

        assertThat(stale.getStatus()).isEqualTo(ReservationStatus.EXPIRED);
        assertThat(waiting.getStatus()).isEqualTo(ReservationStatus.HELD);
        assertThat(waiting.getHeldUntil()).isEqualTo(TODAY.plusDays(2));
    }

    @Test
    void fulfill_marksActiveReservationOfReader() {
        Reservation held = new Reservation(book, reader, Instant.now(clock));
        held.hold(TODAY.plusDays(3));
        when(reservations.findFirstByBookIsbnAndReaderCardNumberAndStatusIn(ISBN, CARD, ReservationStatus.ACTIVE))
                .thenReturn(Optional.of(held));

        service.fulfill(ISBN, CARD);

        assertThat(held.getStatus()).isEqualTo(ReservationStatus.FULFILLED);
    }

    @Test
    void positionOf_onlyForWaiting() {
        Reservation waiting = new Reservation(book, reader, Instant.now(clock));
        when(reservations.countAhead(any(), any(), any(), any())).thenReturn(2L);
        assertThat(service.positionOf(waiting)).isEqualTo(3);

        waiting.hold(TODAY);
        assertThat(service.positionOf(waiting)).isNull();
    }

    @Test
    void reservationStateMachine_rejectsIllegalTransitions() {
        Reservation r = new Reservation(book, reader, Instant.now(clock));
        assertThatThrownBy(r::expire).isInstanceOf(IllegalStateException.class);
        r.cancel();
        assertThatThrownBy(r::fulfill).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> r.hold(TODAY)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new Reservation(null, reader, Instant.now(clock)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
