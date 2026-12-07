package kg.course.library.web;

import kg.course.library.entity.AuditAction;
import kg.course.library.service.AuditService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/** ЛР 10, задание 3: страница журнала действий (ADMIN) — фильтры и пагинация по 20. */
@Controller
public class AuditPageController {

    private final AuditService audit;

    public AuditPageController(AuditService audit) {
        this.audit = audit;
    }

    @GetMapping("/admin/audit")
    public String page(@RequestParam(required = false) String username,
                       @RequestParam(required = false) AuditAction action,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        model.addAttribute("username", username);
        model.addAttribute("action", action);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("actions", AuditAction.values());
        try {
            model.addAttribute("page", audit.search(username, action, from, to,
                    PageRequest.of(Math.max(page, 0), 20, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))));
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
        }
        return "admin/audit";
    }
}
