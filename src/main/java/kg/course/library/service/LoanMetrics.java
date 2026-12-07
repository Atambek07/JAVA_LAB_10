package kg.course.library.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import kg.course.library.entity.ReaderCategory;
import kg.course.library.repository.LoanRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

/**
 * ЛР 9, задание 6: бизнес-метрики выдач в {@link MeterRegistry} (видны в /actuator/metrics и Prometheus).
 * <ul>
 *   <li>{@code library.loans.issued} — Counter, тег {@code category} (категория читателя);</li>
 *   <li>{@code library.loans.rejected} — Counter, тег {@code reason}: {@code overdue}, {@code limit}, {@code no_copies}, {@code unpaid_fines} (ЛР 10);</li>
 *   <li>{@code library.loans.active} — Gauge, число активных выдач (запрос к БД при каждом чтении метрики).</li>
 * </ul>
 * Счётчики всех категорий и причин регистрируются сразу с нулём — метрика есть до первой выдачи.
 */
@Component
public class LoanMetrics {

    public static final String ISSUED = "library.loans.issued";
    public static final String REJECTED = "library.loans.rejected";
    public static final String ACTIVE = "library.loans.active";
    public static final List<String> REJECT_REASONS = List.of("overdue", "limit", "no_copies", "unpaid_fines");

    private final MeterRegistry registry;

    public LoanMetrics(MeterRegistry registry, LoanRepository loans) {
        this.registry = registry;
        for (ReaderCategory category : ReaderCategory.values()) {
            issuedCounter(category);
        }
        REJECT_REASONS.forEach(this::rejectedCounter);
        Gauge.builder(ACTIVE, loans, LoanRepository::countByReturnedOnIsNull)
                .description("Текущее количество активных выдач")
                .strongReference(true)
                .register(registry);
    }

    /**
     * Выдача засчитывается только после фиксации транзакции: пакетная выдача, откатившаяся
     * на третьей книге, не должна увеличить счётчик на две.
     */
    public void issued(ReaderCategory category) {
        Counter counter = issuedCounter(category);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    counter.increment();
                }
            });
        } else {
            counter.increment();
        }
    }

    /** Отказ — факт сам по себе (транзакция откатится как раз из-за него), считается сразу. */
    public void rejected(String reason) {
        rejectedCounter(reason).increment();
    }

    private Counter issuedCounter(ReaderCategory category) {
        return Counter.builder(ISSUED).description("Количество выданных книг")
                .tag("category", category.name()).register(registry);
    }

    private Counter rejectedCounter(String reason) {
        return Counter.builder(REJECTED).description("Количество отказов в выдаче")
                .tag("reason", reason).register(registry);
    }
}
