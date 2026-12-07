package kg.course.library.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kg.course.library.entity.ReaderCategory;
import kg.course.library.repository.LoanRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** ЛР 9, задание 6: счётчики выдач/отказов и Gauge активных выдач. */
class LoanMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final LoanRepository loans = mock(LoanRepository.class);
    private final LoanMetrics metrics = new LoanMetrics(registry, loans);

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    double issued(ReaderCategory category) {
        return registry.get(LoanMetrics.ISSUED).tag("category", category.name()).counter().count();
    }

    @Test
    void allCountersExistWithZero_beforeFirstLoan() {
        for (ReaderCategory category : ReaderCategory.values()) {
            assertThat(issued(category)).isZero();
        }
        for (String reason : LoanMetrics.REJECT_REASONS) {
            assertThat(registry.get(LoanMetrics.REJECTED).tag("reason", reason).counter().count()).isZero();
        }
    }

    @Test
    void issuedOutsideTransaction_countsImmediately() {
        metrics.issued(ReaderCategory.TEACHER);

        assertThat(issued(ReaderCategory.TEACHER)).isEqualTo(1);
        assertThat(issued(ReaderCategory.STUDENT)).isZero();
    }

    @Test
    void issuedInTransaction_countsOnlyAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        metrics.issued(ReaderCategory.STUDENT);
        metrics.issued(ReaderCategory.STUDENT);
        assertThat(issued(ReaderCategory.STUDENT)).isZero();

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

        assertThat(issued(ReaderCategory.STUDENT)).isEqualTo(2);
    }

    @Test
    void rolledBackTransaction_isNotCounted() {
        TransactionSynchronizationManager.initSynchronization();
        metrics.issued(ReaderCategory.GUEST);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        assertThat(issued(ReaderCategory.GUEST)).isZero();
    }

    @Test
    void rejected_countsByReason() {
        metrics.rejected("limit");
        metrics.rejected("limit");
        metrics.rejected("no_copies");

        assertThat(registry.get(LoanMetrics.REJECTED).tag("reason", "limit").counter().count()).isEqualTo(2);
        assertThat(registry.get(LoanMetrics.REJECTED).tag("reason", "no_copies").counter().count()).isEqualTo(1);
    }

    @Test
    void activeGauge_readsRepositoryOnEachRead() {
        when(loans.countByReturnedOnIsNull()).thenReturn(4L, 5L);

        assertThat(registry.get(LoanMetrics.ACTIVE).gauge().value()).isEqualTo(4);
        assertThat(registry.get(LoanMetrics.ACTIVE).gauge().value()).isEqualTo(5);
    }
}
