package kg.course.library.service;

import kg.course.library.entity.ReaderCategory;
import kg.course.library.repository.BookStat;
import kg.course.library.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
}
