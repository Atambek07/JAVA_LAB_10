package kg.course.library.service;

import kg.course.library.entity.Book;
import kg.course.library.entity.Fine;
import kg.course.library.entity.Isbn;
import kg.course.library.entity.Loan;
import kg.course.library.entity.Reader;
import kg.course.library.entity.ReaderCategory;
import kg.course.library.repository.FineRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ЛР 10, задание 2: начисление и оплата штрафов, ставки категорий. */
@ExtendWith(MockitoExtension.class)
class FineServiceTest {

    static final LocalDate DUE = LocalDate.of(2026, 3, 10);

    @Mock
    FineRepository repository;
    @Mock
    AuditService audit;
    @InjectMocks
    FineService service;

    static Loan loan(ReaderCategory category) {
        Book book = new Book(new Isbn("978-0-13-468599-1"), "Effective Java", List.of("Bloch"), 2018, 1);
        return new Loan(book, new Reader("R-00001", "Читатель", category), DUE.minusDays(14), DUE, null);
    }

    @ParameterizedTest
    @CsvSource({"STUDENT, 1, 5.00", "STUDENT, 4, 20.00", "TEACHER, 10, 30.00", "GUEST, 3, 30.00"})
    void fineFor_rateTimesDays(ReaderCategory category, long days, String expected) {
        assertThat(category.fineFor(days)).isEqualByComparingTo(expected);
        assertThat(category.fineFor(days).scale()).isEqualTo(2);
    }

    @Test
    void fineFor_nonPositiveDays_rejected() {
        assertThatThrownBy(() -> ReaderCategory.STUDENT.fineFor(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void accrueIfLate_onTimeOrEarly_noFine() {
        assertThat(service.accrueIfLate(loan(ReaderCategory.STUDENT), DUE)).isEmpty();
        assertThat(service.accrueIfLate(loan(ReaderCategory.STUDENT), DUE.minusDays(1))).isEmpty();
        verify(repository, never()).save(any());
    }

    @Test
    void accrueIfLate_late_savesFineWithCategoryRate() {
        when(repository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));

        Fine fine = service.accrueIfLate(loan(ReaderCategory.GUEST), DUE.plusDays(3)).orElseThrow();

        assertThat(fine.getDaysOverdue()).isEqualTo(3);
        assertThat(fine.getAmount()).isEqualByComparingTo(new BigDecimal("30.00"));
        assertThat(fine.getAccruedOn()).isEqualTo(DUE.plusDays(3));
        assertThat(fine.getBookIsbn()).isEqualTo("9780134685991");
        assertThat(fine.isPaid()).isFalse();
    }

    @Test
    void pay_unknown_notFound() {
        when(repository.findWithReaderById(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.pay(7L, DUE)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void pay_marksPaid_secondPayConflicts() {
        Fine fine = Fine.forLateReturn(loan(ReaderCategory.STUDENT), DUE.plusDays(2));
        when(repository.findWithReaderById(1L)).thenReturn(Optional.of(fine));
        when(repository.save(fine)).thenReturn(fine);

        assertThat(service.pay(1L, DUE.plusDays(5)).getPaidOn()).isEqualTo(DUE.plusDays(5));
        verify(audit).record(org.mockito.ArgumentMatchers.eq(kg.course.library.entity.AuditAction.FINE_PAID),
                org.mockito.ArgumentMatchers.eq("FINE"), org.mockito.ArgumentMatchers.eq(1L), any());
        // повторная оплата — IllegalStateException → 409 в ApiExceptionHandler
        assertThatThrownBy(() -> service.pay(1L, DUE.plusDays(6))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void pay_beforeAccrual_rejected() {
        Fine fine = Fine.forLateReturn(loan(ReaderCategory.STUDENT), DUE.plusDays(2));
        when(repository.findWithReaderById(1L)).thenReturn(Optional.of(fine));
        assertThatThrownBy(() -> service.pay(1L, DUE)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void search_unpaidOnlyForReader_filtersPaid() {
        Fine unpaid = Fine.forLateReturn(loan(ReaderCategory.STUDENT), DUE.plusDays(1));
        Fine paid = Fine.forLateReturn(loan(ReaderCategory.STUDENT), DUE.plusDays(1));
        paid.pay(DUE.plusDays(2));
        when(repository.findByReaderCardNumberOrderByAccruedOnDescIdDesc("R-00001")).thenReturn(List.of(unpaid, paid));

        assertThat(service.search(" R-00001 ", true)).containsExactly(unpaid);
        assertThat(service.search("R-00001", false)).hasSize(2);
    }

    @Test
    void search_withoutReader_usesUnpaidOrAllQuery() {
        when(repository.findByPaidOnIsNullOrderByAccruedOnAscIdAsc()).thenReturn(List.of());
        when(repository.findAllByOrderByAccruedOnDescIdDesc()).thenReturn(List.of());
        assertThat(service.search(null, true)).isEmpty();
        assertThat(service.search("", false)).isEmpty();
        verify(repository).findByPaidOnIsNullOrderByAccruedOnAscIdAsc();
        verify(repository).findAllByOrderByAccruedOnDescIdDesc();
    }
}
