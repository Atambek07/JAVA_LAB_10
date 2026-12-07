package kg.course.library.service;

import kg.course.library.entity.Isbn;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР 7, задание 3: два одновременных запроса на выдачу книги, у которой остался один
 * экземпляр, должны в сумме создать не более одной выдачи. Настоящий PostgreSQL
 * (Testcontainers): гонка возникает между транзакциями в БД.
 */
@SpringBootTest
class LastCopyRaceTest {

    private static final Logger log = LoggerFactory.getLogger(LastCopyRaceTest.class);

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private LibraryService library;
    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM fines WHERE book_isbn LIKE '9789%'");
        jdbc.update("DELETE FROM loans WHERE book_isbn LIKE '9789%'");
        jdbc.update("DELETE FROM books WHERE isbn LIKE '9789%'");
        jdbc.update("DELETE FROM readers WHERE card_number LIKE 'R-9%'");
    }

    @Test
    void twoConcurrentIssuesOfLastCopy_createAtMostOneLoan() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                String isbn = "97890000000" + (10 + round);
                String cardA = "R-9%04d".formatted(2 * round);
                String cardB = "R-9%04d".formatted(2 * round + 1);
                jdbc.update("INSERT INTO books (isbn, title, year, copies, version) VALUES (?, 'Гонка', 2020, 1, 0)", isbn);
                jdbc.update("INSERT INTO readers (card_number, full_name, category) VALUES (?, 'A', 'STUDENT'), (?, 'B', 'STUDENT')",
                        cardA, cardB);

                CountDownLatch start = new CountDownLatch(1);
                List<Future<Boolean>> results = List.of(
                        pool.submit(issue(cardA, isbn, start)), pool.submit(issue(cardB, isbn, start)));
                start.countDown();
                long issued = 0;
                for (Future<Boolean> result : results) {
                    issued += result.get() ? 1 : 0;
                }
                Integer loans = jdbc.queryForObject("SELECT count(*) FROM loans WHERE book_isbn = ?", Integer.class, isbn);
                log.info("Раунд {}: успешных выдач {}, строк в loans {}", round, issued, loans);

                assertThat(loans).as("раунд %d: выдач последнего экземпляра", round).isEqualTo(1);
                assertThat(issued).as("раунд %d: успешных вызовов", round).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * ЛР 10 (критика): два одновременных возврата одной просроченной выдачи (двойной клик «Возврат»).
     * Второй получает конфликт версии или «уже возвращена» — один штраф и одна запись LOAN_RETURNED.
     */
    @Test
    void twoConcurrentReturnsOfSameLoan_oneFineOneAuditEntry() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {
                String isbn = "97890000001" + (10 + round);
                String card = "R-9%04d".formatted(100 + round);
                jdbc.update("INSERT INTO books (isbn, title, year, copies, version) VALUES (?, 'Гонка', 2020, 1, 0)", isbn);
                jdbc.update("INSERT INTO readers (card_number, full_name, category) VALUES (?, 'A', 'STUDENT')", card);
                Long loanId = jdbc.queryForObject("INSERT INTO loans (book_isbn, card_number, issued_on, due_on) "
                        + "VALUES (?, ?, CURRENT_DATE - 20, CURRENT_DATE - 5) RETURNING id", Long.class, isbn, card);

                CountDownLatch start = new CountDownLatch(1);
                List<Future<Boolean>> results = List.of(
                        pool.submit(returnLoan(loanId, start)), pool.submit(returnLoan(loanId, start)));
                start.countDown();
                long returned = 0;
                for (Future<Boolean> result : results) {
                    returned += result.get() ? 1 : 0;
                }
                assertThat(returned).as("раунд %d: успешных возвратов", round).isEqualTo(1);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM fines WHERE loan_id = ?", Integer.class, loanId))
                        .isEqualTo(1);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action = 'LOAN_RETURNED' AND entity_id = ?",
                        Integer.class, String.valueOf(loanId))).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private Callable<Boolean> returnLoan(long loanId, CountDownLatch start) {
        return () -> {
            SecurityContextHolder.getContext().setAuthentication(
                    new TestingAuthenticationToken("librarian", null, "ROLE_LIBRARIAN"));
            try {
                start.await();
                library.returnBook(loanId, LocalDate.now());
                return true;
            } catch (IllegalStateException | org.springframework.dao.OptimisticLockingFailureException e) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
    }

    /** Выдача от имени библиотекаря (issueBook защищён @PreAuthorize); true — выдана, false — нет экземпляров. */
    private Callable<Boolean> issue(String card, String isbn, CountDownLatch start) {
        return () -> {
            SecurityContextHolder.getContext().setAuthentication(
                    new TestingAuthenticationToken("librarian", null, "ROLE_LIBRARIAN"));
            try {
                start.await();
                library.issueBook(card, new Isbn(isbn), LocalDate.now());
                return true;
            } catch (BookUnavailableException e) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
    }
}
