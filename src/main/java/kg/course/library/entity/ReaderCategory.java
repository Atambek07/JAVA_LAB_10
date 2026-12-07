package kg.course.library.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.time.LocalDate;

public enum ReaderCategory {
    STUDENT(14, 3, "5.00"),
    TEACHER(30, 10, "3.00"),
    GUEST(7, 1, "10.00");

    private final int loanDays;
    private final int maxBooks;
    /** ЛР 10, задание 2: штраф за один день просрочки, сом (точная десятичная сумма). */
    private final BigDecimal finePerDay;

    ReaderCategory(int loanDays, int maxBooks, String finePerDay) {
        this.loanDays = loanDays;
        this.maxBooks = maxBooks;
        this.finePerDay = new BigDecimal(finePerDay);
    }

    public int loanDays() { return loanDays; }
    public int maxBooks() { return maxBooks; }

    public BigDecimal finePerDay() { return finePerDay; }

    /** Штраф за {@code daysOverdue} дней: ставка × дни, два знака после запятой. */
    public BigDecimal fineFor(long daysOverdue) {
        if (daysOverdue <= 0) {
            throw new IllegalArgumentException("Число дней просрочки должно быть положительным: " + daysOverdue);
        }
        return finePerDay.multiply(BigDecimal.valueOf(daysOverdue)).setScale(2, RoundingMode.HALF_UP);
    }

    public LocalDate dueDate(LocalDate issuedOn) {
        if (issuedOn == null) {
            throw new IllegalArgumentException("Дата выдачи не может быть null");
        }
        return issuedOn.plusDays(loanDays);
    }
}
