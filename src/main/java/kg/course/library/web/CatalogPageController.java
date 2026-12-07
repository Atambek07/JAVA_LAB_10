package kg.course.library.web;

import kg.course.library.entity.Isbn;
import kg.course.library.service.AuthService;
import kg.course.library.service.LibraryService;
import kg.course.library.service.NotFoundException;
import kg.course.library.service.ReservationException;
import kg.course.library.service.ReservationService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import kg.course.library.entity.Author;
import kg.course.library.entity.Book;
import kg.course.library.service.CoverService;
import kg.course.library.service.ViewCounter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * ЛР 8, задания 2 и 4: страницы каталога. Работают через сервисный слой, не через REST API.
 * Запрос от HTMX (заголовок {@code HX-Request}) получает только фрагмент таблицы.
 */
@Controller
public class CatalogPageController {

    static final int PAGE_SIZE = 10;

    /** Строка таблицы каталога: книга, авторы через запятую и свободные экземпляры. */
    public record BookRow(Book book, String authors, int available) {
    }

    private final LibraryService library;
    private final CoverService covers;
    private final ViewCounter viewCounter;
    private final ReservationService reservations;
    private final AuthService accounts;

    public CatalogPageController(LibraryService library, CoverService covers, ViewCounter viewCounter,
                                 ReservationService reservations, AuthService accounts) {
        this.library = library;
        this.covers = covers;
        this.viewCounter = viewCounter;
        this.reservations = reservations;
        this.accounts = accounts;
    }

    /** Каталог: 10 книг на странице, поиск по названию и автору; параметры поиска идут в ссылки страниц. */
    @GetMapping("/books")
    public String list(@RequestParam(required = false) String title,
                       @RequestParam(required = false) String author,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestHeader(value = "HX-Request", required = false) String htmx,
                       Model model) {
        Page<Book> books = library.searchCatalog(title, author,
                PageRequest.of(Math.max(page, 0), PAGE_SIZE, Sort.by("title")));
        model.addAttribute("rows", books.getContent().stream().map(this::row).toList());
        model.addAttribute("page", books);
        model.addAttribute("title", title == null ? "" : title);
        model.addAttribute("author", author == null ? "" : author);
        // задание 4: HTMX заменяет только блок таблицы — отдаём фрагмент без макета
        return htmx != null ? "books/list :: table" : "books/list";
    }

    /** Карточка книги; просмотр учитывается так же, как GET /api/books/{isbn} (ЛР 7). */
    @GetMapping("/books/{isbn}")
    public String view(@PathVariable String isbn, Authentication authentication, Model model) {
        Book book = library.getBook(new Isbn(isbn));
        viewCounter.increment(book.getIsbn().value());
        BookRow row = row(book);
        model.addAttribute("row", row);
        model.addAttribute("hasCover", covers.find(book.getIsbn()).isPresent());
        // ЛР 10, задание 1: читатель видит свою бронь или кнопку «Забронировать», библиотекарь — очередь
        if (hasRole(authentication, "ROLE_READER")) {
            accounts.cardNumberOf(authentication.getName()).ifPresent(card -> {
                var mine = reservations.reservationsOf(card).stream()
                        .filter(r -> r.getBook().getIsbn().equals(book.getIsbn()) && r.getStatus().isActive())
                        .findFirst();
                model.addAttribute("myReservation", mine.orElse(null));
                model.addAttribute("myPosition", mine.map(reservations::positionOf).orElse(null));
                model.addAttribute("canReserve", mine.isEmpty() && row.available() <= 0);
            });
        }
        if (hasRole(authentication, "ROLE_LIBRARIAN") || hasRole(authentication, "ROLE_ADMIN")) {
            model.addAttribute("queue", reservations.queue(book.getIsbn()));
        }
        return "books/view";
    }

    /** ЛР 10, задание 1: кнопка «Забронировать» (Post/Redirect/Get, итог — одноразовое сообщение). */
    @PostMapping("/books/{isbn}/reserve")
    public String reserve(@PathVariable String isbn, Authentication authentication, RedirectAttributes redirect) {
        String card = accounts.cardNumberOf(authentication.getName())
                .orElseThrow(() -> new NotFoundException("У пользователя нет читательского билета"));
        try {
            var reservation = reservations.reserve(card, new Isbn(isbn));
            redirect.addFlashAttribute("message", "Книга забронирована, ваше место в очереди: "
                    + reservations.positionOf(reservation));
        } catch (ReservationException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/books/" + new Isbn(isbn).value();
    }

    private static boolean hasRole(Authentication authentication, String role) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(role));
    }

    /**
     * Задание 4: удаление из таблицы кнопкой с hx-delete. Успех — пустой ответ 200: HTMX заменяет
     * строку пустотой, и она исчезает. Нельзя удалить (активные выдачи) — та же строка с текстом ошибки.
     */
    @DeleteMapping("/books/{isbn}")
    public Object delete(@PathVariable String isbn, Model model) {
        Isbn id = new Isbn(isbn);
        try {
            library.removeBook(id);
            covers.deleteFilesOf(id);
            return ResponseEntity.ok("");
        } catch (IllegalStateException e) {
            model.addAttribute("r", row(library.getBook(id)));
            model.addAttribute("rowError", e.getMessage());
            return "books/list :: row";
        }
    }

    private BookRow row(Book book) {
        List<String> names = book.getAuthors().stream().map(Author::getName).sorted().toList();
        return new BookRow(book, String.join(", ", names), library.availableCopies(book.getIsbn()));
    }
}
