package kg.course.library.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * ЛР 10, задание 2: штраф за просрочку. Сумма — {@link BigDecimal} (в БД numeric(10,2)):
 * двоичный {@code double} не представляет 0,10 точно, и суммы копеек «плыли» бы.
 */
@Entity
@Table(name = "fines")
public class Fine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Выдача, за которую начислен штраф; null, если выдачу удалили вместе с книгой. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_id", unique = true)
    private Loan loan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_number", nullable = false)
    private Reader reader;

    @Column(name = "book_isbn", nullable = false, length = 13)
    private String bookIsbn;

    @Column(name = "book_title", nullable = false)
    private String bookTitle;

    @Column(name = "days_overdue", nullable = false)
    private int daysOverdue;

    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "accrued_on", nullable = false)
    private LocalDate accruedOn;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    /** ЛР 10: оптимистическая блокировка (V11) — одновременные изменения одной строки → 409. */
    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    protected Fine() {
    }

    /** Штраф за возврат {@code loan} в день {@code returnedOn}, если он позже срока. */
    public static Fine forLateReturn(Loan loan, LocalDate returnedOn) {
        long days = ChronoUnit.DAYS.between(loan.getDueOn(), returnedOn);
        if (days <= 0) {
            throw new IllegalArgumentException("Книга возвращена в срок — штрафа нет");
        }
        Fine fine = new Fine();
        fine.loan = loan;
        fine.reader = loan.getReader();
        fine.bookIsbn = loan.getBook().getIsbn().value();
        fine.bookTitle = loan.getBook().getTitle();
        fine.daysOverdue = Math.toIntExact(days);
        fine.amount = loan.getReader().getCategory().fineFor(days);
        fine.accruedOn = returnedOn;
        return fine;
    }

    /** Оплата; повторная — 409. */
    public void pay(LocalDate date) {
        if (paidOn != null) {
            throw new IllegalStateException("Штраф №" + id + " уже оплачен " + paidOn);
        }
        if (date.isBefore(accruedOn)) {
            throw new IllegalArgumentException("Дата оплаты не может быть раньше начисления");
        }
        this.paidOn = date;
    }

    public boolean isPaid() {
        return paidOn != null;
    }

    public Long getId() {
        return id;
    }

    public Loan getLoan() {
        return loan;
    }

    public Reader getReader() {
        return reader;
    }

    public String getBookIsbn() {
        return bookIsbn;
    }

    public String getBookTitle() {
        return bookTitle;
    }

    public int getDaysOverdue() {
        return daysOverdue;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getAccruedOn() {
        return accruedOn;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Fine other = (Fine) o;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Fine{id=" + id + ", amount=" + amount + ", accruedOn=" + accruedOn + ", paidOn=" + paidOn + "}";
    }
}
