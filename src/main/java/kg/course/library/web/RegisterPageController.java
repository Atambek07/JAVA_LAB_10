package kg.course.library.web;

import jakarta.validation.Valid;
import kg.course.library.entity.ReaderCategory;
import kg.course.library.entity.User;
import kg.course.library.service.AuthService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Objects;

/**
 * ЛР 10: регистрация читателя через веб — ссылка со страницы входа. Создаёт читателя с номером билета
 * и учётную запись READER тем же {@link AuthService#registerReader}, что и POST /api/auth/register
 * (одна транзакция, запись USER_CREATED в журнал). После успеха — PRG на /login с сообщением.
 */
@Controller
public class RegisterPageController {

    /** Пункт выпадающего списка категорий: значение enum и подпись со сроком и лимитом. */
    public record CategoryOption(ReaderCategory value, String label) {
    }

    static final List<CategoryOption> CATEGORIES = List.of(
            new CategoryOption(ReaderCategory.STUDENT, "Студент — 14 дней, до 3 книг"),
            new CategoryOption(ReaderCategory.TEACHER, "Преподаватель — 30 дней, до 10 книг"),
            new CategoryOption(ReaderCategory.GUEST, "Гость — 7 дней, 1 книга"));

    private final AuthService authService;

    public RegisterPageController(AuthService authService) {
        this.authService = authService;
    }

    @ModelAttribute("categories")
    public List<CategoryOption> categories() {
        return CATEGORIES;
    }

    @GetMapping("/register")
    public String form(Authentication authentication, Model model) {
        if (isLoggedIn(authentication)) {
            return "redirect:/books";
        }
        model.addAttribute("form", new RegisterForm());
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult errors,
                           Authentication authentication, RedirectAttributes redirect) {
        if (isLoggedIn(authentication)) {
            return "redirect:/books";
        }
        if (!errors.hasFieldErrors("password") && !Objects.equals(form.getPassword(), form.getConfirmPassword())) {
            errors.rejectValue("confirmPassword", "mismatch", "Пароли не совпадают");
        }
        if (errors.hasErrors()) {
            return "register";
        }
        try {
            User user = authService.registerReader(form.getUsername(), form.getPassword(), form.getFullName(),
                    form.getCategory());
            redirect.addFlashAttribute("message", "Регистрация прошла: читательский билет "
                    + user.getReader().getCardNumber() + ". Войдите под именем " + user.getUsername() + ".");
            redirect.addFlashAttribute("username", user.getUsername());
            return "redirect:/login";
        } catch (IllegalStateException e) {
            // AuthService.requireFreeUsername: имя уже занято
            errors.rejectValue("username", "taken", "Имя пользователя " + form.getUsername() + " уже занято");
            return "register";
        } catch (DataIntegrityViolationException e) {
            // гонка двух одновременных регистраций (уникальные индексы users.username, readers.card_number)
            errors.reject("conflict", "Не удалось зарегистрироваться: данные изменились одновременно. Повторите попытку.");
            return "register";
        }
    }

    private static boolean isLoggedIn(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
