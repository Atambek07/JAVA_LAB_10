package kg.course.library.web;

import com.jayway.jsonpath.JsonPath;
import kg.course.library.config.TestClockConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР 10, задание 2: «возврат с просрочкой — штраф — отказ в выдаче (409) — оплата — выдача» и отчёт по месяцам
 * на PostgreSQL (Testcontainers). Сегодня — 2026-03-20 ({@link TestClockConfig}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class FineIntegrationTest {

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

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;

    static JwtRequestPostProcessor librarian() {
        return jwt().jwt(t -> t.subject("fine-librarian").claim("roles", List.of("LIBRARIAN")))
                .authorities(new SimpleGrantedAuthority("ROLE_LIBRARIAN"));
    }

    static JwtRequestPostProcessor guest() {
        return jwt().jwt(t -> t.subject("fine-guest").claim("roles", List.of("READER")).claim("cardNumber", "R-00002"))
                .authorities(new SimpleGrantedAuthority("ROLE_READER"));
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM fines");
        jdbc.update("DELETE FROM loans");
    }

    String issueJson() {
        return "{\"cardNumber\":\"R-00002\",\"isbn\":\"9785446111012\"}";
    }

    @Test
    void lateReturn_fine_blocksIssue_untilPaid_andReport() throws Exception {
        // гость (10 сом/день) взял книгу 1 марта со сроком 8 марта — сегодня 20 марта, просрочка 12 дней
        jdbc.update("INSERT INTO loans (book_isbn, card_number, issued_on, due_on) "
                + "VALUES ('9785446111012', 'R-00002', DATE '2026-03-01', DATE '2026-03-08')");
        long loanId = jdbc.queryForObject("SELECT id FROM loans", Long.class);

        mockMvc.perform(post("/api/loans/{id}/return", loanId).with(librarian())).andExpect(status().isOk());

        String fines = mockMvc.perform(get("/api/me/fines").with(guest()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].daysOverdue").value(12))
                .andExpect(jsonPath("$[0].amount").value(120.00))
                .andExpect(jsonPath("$[0].paid").value(false))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long fineId = ((Number) JsonPath.read(fines, "$[0].id")).longValue();

        // шестое правило: неоплаченный штраф — 409 ProblemDetail
        mockMvc.perform(post("/api/loans").with(librarian()).contentType(MediaType.APPLICATION_JSON).content(issueJson()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("неоплаченные штрафы")));

        // список неоплаченных у библиотекаря; читателю оплата недоступна
        mockMvc.perform(get("/api/fines").param("unpaid", "true").with(librarian()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(post("/api/fines/{id}/pay", fineId).with(guest())).andExpect(status().isForbidden());

        mockMvc.perform(post("/api/fines/{id}/pay", fineId).with(librarian()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paid").value(true))
                .andExpect(jsonPath("$.paidOn").value("2026-03-20"));
        mockMvc.perform(post("/api/fines/{id}/pay", fineId).with(librarian())).andExpect(status().isConflict());
        mockMvc.perform(post("/api/fines/{id}/pay", 999_999).with(librarian())).andExpect(status().isNotFound());

        // после оплаты выдача снова разрешена
        mockMvc.perform(post("/api/loans").with(librarian()).contentType(MediaType.APPLICATION_JSON).content(issueJson()))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/reports/fines").param("year", "2026").with(librarian()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.months.length()").value(12))
                .andExpect(jsonPath("$.months[2].month").value(3))
                .andExpect(jsonPath("$.months[2].accrued").value(120.00))
                .andExpect(jsonPath("$.months[2].paid").value(120.00))
                .andExpect(jsonPath("$.months[0].accrued").value(0))
                .andExpect(jsonPath("$.totalAccrued").value(120.00));
        mockMvc.perform(get("/api/reports/fines").param("year", "1999").with(librarian()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnOnTime_noFine() throws Exception {
        jdbc.update("INSERT INTO loans (book_isbn, card_number, issued_on, due_on) "
                + "VALUES ('9785446111012', 'R-00002', DATE '2026-03-15', DATE '2026-03-22')");
        long loanId = jdbc.queryForObject("SELECT id FROM loans", Long.class);

        mockMvc.perform(post("/api/loans/{id}/return", loanId).with(librarian())).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/fines").with(guest()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
