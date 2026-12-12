package kg.course.library.service;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Профиль demo: готовые учётки, книга без свободных экземпляров, бронь сразу после входа, восстановление. */
@SpringBootTest(properties = "app.demo.password=Demo12345")
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class DemoDataInitializerIntegrationTest {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static final String ISBN = "9780132350884";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    DemoDataInitializer initializer;
    @Autowired
    Clock clock;

    int activeHolderLoans() {
        return jdbc.queryForObject("""
                SELECT count(*) FROM loans l JOIN users u ON u.card_number = l.card_number
                WHERE u.username = 'reader2' AND l.book_isbn = ? AND l.returned_on IS NULL""", Integer.class, ISBN);
    }

    @Test
    void startup_createsAccountsAndIssuedBook_readerCanReserveRightAway() throws Exception {
        assertThat(jdbc.queryForList("SELECT username || ':' || role FROM users WHERE username IN ('librarian', 'reader', 'reader2') ORDER BY username", String.class))
                .containsExactly("librarian:LIBRARIAN", "reader:READER", "reader2:READER");
        assertThat(activeHolderLoans()).isEqualTo(1);

        mockMvc.perform(get("/api/books/" + ISBN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableCopies").value(0));
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Демо-учётки")))
                .andExpect(content().string(containsString("Demo12345")));

        // настоящий вход демо-читателя и бронь
        String login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"reader\",\"password\":\"Demo12345\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String token = JsonPath.read(login, "$.accessToken");
        mockMvc.perform(post("/api/me/reservations").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"isbn\":\"" + ISBN + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING"));
        jdbc.update("DELETE FROM reservations");

        // повторное восстановление ничего не дублирует
        initializer.restore();
        assertThat(activeHolderLoans()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE username IN ('librarian', 'reader', 'reader2')", Integer.class))
                .isEqualTo(3);
    }

    @Test
    void restore_returnsLoanBeforeDueDate_andIssuesItAgain_withoutFine() {
        LocalDate today = LocalDate.now(clock);
        jdbc.update("UPDATE loans SET due_on = ? WHERE book_isbn = ? AND returned_on IS NULL", today, ISBN);

        initializer.restore();

        assertThat(activeHolderLoans()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT due_on FROM loans WHERE book_isbn = ? AND returned_on IS NULL", LocalDate.class, ISBN))
                .isAfter(today);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fines", Integer.class)).isZero();
    }
}
