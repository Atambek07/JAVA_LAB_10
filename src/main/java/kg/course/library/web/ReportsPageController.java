package kg.course.library.web;

import kg.course.library.service.ReportService;
import kg.course.library.service.OverdueReportService;
import kg.course.library.service.ViewCounter;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * ЛР 8: страница «Отчёты» (LIBRARIAN, ADMIN) — готовые отчёты ЛР 4–7 (решение пользователя).
 * Скачивание CSV — свой адрес страницы: /api/reports/files требует JWT, а у браузера только сессия.
 * Защита от обхода каталогов та же — {@link OverdueReportService#resolveFile}.
 */
@Controller
public class ReportsPageController {

    private final ReportService reports;
    private final ViewCounter viewCounter;
    private final OverdueReportService overdueReports;
    private final java.time.Clock clock;

    public ReportsPageController(ReportService reports, ViewCounter viewCounter,
                                 OverdueReportService overdueReports, java.time.Clock clock) {
        this.clock = clock;
        this.reports = reports;
        this.viewCounter = viewCounter;
        this.overdueReports = overdueReports;
    }

    @GetMapping("/reports")
    public String page(@org.springframework.web.bind.annotation.RequestParam(required = false) Integer year,
                       Model model) {
        // ЛР 10, задание 2: отчёт по штрафам за год (по умолчанию — текущий)
        model.addAttribute("fines", reports.finesReport(year != null ? year : java.time.LocalDate.now(clock).getYear()));
        model.addAttribute("top", reports.topBooks(5));
        model.addAttribute("byCategory", reports.loansByCategory());
        model.addAttribute("views", viewCounter.snapshot());
        model.addAttribute("files", overdueReports.listFiles());
        return "reports/index";
    }

    @GetMapping("/reports/files/{name}")
    public ResponseEntity<Resource> download(@PathVariable String name) {
        Path file = overdueReports.resolveFile(name);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.getFileName().toString(), StandardCharsets.UTF_8).build().toString())
                .body(new FileSystemResource(file));
    }
}
