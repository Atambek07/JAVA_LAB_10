package kg.course.library.service;

import kg.course.library.entity.ReaderCategory;
import kg.course.library.repository.BookStat;
import kg.course.library.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;

/**
 * ЛР 10, задание 4: отчёты для контроллеров. Контроллеры больше не обращаются
 * к {@link ReportRepository} напрямую — только через сервисный слой.
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    private final ReportRepository reports;

    public ReportService(ReportRepository reports) {
        this.reports = reports;
    }

    /** N самых популярных книг по числу выдач; n ≥ 1, иначе 400. */
    public List<BookStat> topBooks(int n) {
        if (n < 1) {
            throw new IllegalArgumentException("Параметр n должен быть не меньше 1, получено: " + n);
        }
        return reports.topBooks(n);
    }

    public Map<ReaderCategory, Long> loansByCategory() {
        return reports.loansByCategory();
    }

    public SortedSet<String> allAuthors() {
        return reports.allAuthors();
    }

    /**
     * ЛР 10, задание 2: GET /api/reports/fines?year=… — все 12 месяцев (месяцы без штрафов — нули)
     * и итоги за год. Год вне 2000…2100 — 400.
     */
    public FinesReport finesReport(int year) {
        if (year < 2000 || year > 2100) {
            throw new IllegalArgumentException("Год должен быть в диапазоне 2000–2100, получено: " + year);
        }
        Map<Integer, ReportRepository.FinesMonth> byMonth = new java.util.HashMap<>();
        reports.finesByMonth(year).forEach(m -> byMonth.put(m.month(), m));
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        List<ReportRepository.FinesMonth> months = java.util.stream.IntStream.rangeClosed(1, 12)
                .mapToObj(m -> byMonth.getOrDefault(m, new ReportRepository.FinesMonth(m, zero, zero)))
                .toList();
        BigDecimal accrued = months.stream().map(ReportRepository.FinesMonth::accrued).reduce(zero, BigDecimal::add);
        BigDecimal paid = months.stream().map(ReportRepository.FinesMonth::paid).reduce(zero, BigDecimal::add);
        return new FinesReport(year, months, accrued, paid);
    }

    /** Отчёт по штрафам за год. */
    public record FinesReport(int year, List<ReportRepository.FinesMonth> months,
                              BigDecimal totalAccrued, BigDecimal totalPaid) {
    }
}
