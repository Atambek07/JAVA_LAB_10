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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * ЛР 10, задание 1: бронь читателя на книгу. Переходы состояний — только методами сущности:
 * WAITING → HELD → FULFILLED | EXPIRED; WAITING | HELD → CANCELLED; WAITING → FULFILLED
 * (читателю выдали свободный экземпляр раньше очереди).
 */
@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_isbn", nullable = false)
    private Book book;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_number", nullable = false)
    private Reader reader;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ReservationStatus status;

    @Column(name = "held_until")
    private LocalDate heldUntil;

    /** ЛР 10: оптимистическая блокировка (V11) — одновременные изменения одной строки → 409. */
    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    protected Reservation() {
    }

    public Reservation(Book book, Reader reader, Instant createdAt) {
        if (book == null || reader == null || createdAt == null) {
            throw new IllegalArgumentException("Книга, читатель и время брони обязательны");
        }
        this.book = book;
        this.reader = reader;
        this.createdAt = createdAt;
        this.status = ReservationStatus.WAITING;
    }

    /** Закрепить экземпляр за читателем до {@code until} включительно. */
    public void hold(LocalDate until) {
        requireStatus(ReservationStatus.WAITING);
        this.status = ReservationStatus.HELD;
        this.heldUntil = Objects.requireNonNull(until);
    }

    /** Книга выдана читателю. */
    public void fulfill() {
        if (!status.isActive()) {
            throw new IllegalStateException("Бронь №" + id + " уже не активна (" + status + ")");
        }
        this.status = ReservationStatus.FULFILLED;
    }

    /** Отмена читателем; закрепление (если было) снимается. */
    public void cancel() {
        if (!status.isActive()) {
            throw new IllegalStateException("Бронь №" + id + " уже не активна (" + status + ")");
        }
        this.status = ReservationStatus.CANCELLED;
        this.heldUntil = null;
    }

    /** Срок закрепления прошёл. */
    public void expire() {
        requireStatus(ReservationStatus.HELD);
        this.status = ReservationStatus.EXPIRED;
    }

    private void requireStatus(ReservationStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Бронь №" + id + " в состоянии " + status + ", ожидалось " + expected);
        }
    }

    public Long getId() {
        return id;
    }

    public Book getBook() {
        return book;
    }

    public Reader getReader() {
        return reader;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public LocalDate getHeldUntil() {
        return heldUntil;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Reservation other = (Reservation) o;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Reservation{id=" + id + ", status=" + status + ", heldUntil=" + heldUntil + "}";
    }
}
