package kg.course.library.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР 10, задание 3: журнал действий на PostgreSQL — запись на каждое действие от имени пользователя,
 * откат действия (пакетная выдача) не оставляет записей, фильтры API и страница только для ADMIN.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuditIntegrationTest {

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

    static JwtRequestPostProcessor as(String username, String role) {
        return jwt().jwt(t -> t.subject(username).claim("roles", List.of(role)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    int count(String action) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = ?", Integer.class, action);
    }

    @Test
    void actionsAreRecorded_withActor_andRollbackLeavesNoEntry() throws Exception {
        // администратор создан при старте — запись от system
        assertThat(jdbc.queryForObject("SELECT username FROM audit_log WHERE action = 'USER_CREATED' ORDER BY id LIMIT 1",
                String.class)).isEqualTo("system");

        mockMvc.perform(post("/api/books").with(as("audit-lib", "LIBRARIAN")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"isbn": "978-0-13-468599-1", "title": "Effective Java",
                                 "authors": ["Джошуа Блох"], "year": 2018, "copies": 1}
                                """))
                .andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT username || ' ' || entity_id FROM audit_log WHERE action = 'BOOK_CREATED'",
                String.class)).isEqualTo("audit-lib 9780134685991");

        String loan = mockMvc.perform(post("/api/loans").with(as("audit-lib", "LIBRARIAN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"R-00003\",\"isbn\":\"9780134685991\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long loanId = ((Number) JsonPath.read(loan, "$.id")).longValue();
        assertThat(count("LOAN_ISSUED")).isEqualTo(1);

        // пакетная выдача: первая книга проходит, вторая (тот же единственный экземпляр) — 409, откат всего
        mockMvc.perform(post("/api/loans/batch").with(as("audit-lib", "LIBRARIAN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"R-00001\",\"isbns\":[\"9785446111012\",\"9780134685991\"]}"))
                .andExpect(status().isConflict());
        assertThat(count("LOAN_ISSUED")).as("откат пакетной выдачи откатывает и журнал").isEqualTo(1);

        mockMvc.perform(post("/api/loans/{id}/return", loanId).with(as("audit-lib", "LIBRARIAN")))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/books/9780134685991").with(as("audit-lib", "LIBRARIAN")))
                .andExpect(status().isNoContent());
        assertThat(count("LOAN_RETURNED")).isEqualTo(1);
        assertThat(count("BOOK_DELETED")).isEqualTo(1);

        // самостоятельная регистрация — от имени нового пользователя
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"audit-reader\",\"password\":\"Secret123\",\"fullName\":\"Аудит Читатель\",\"category\":\"STUDENT\"}"))
                .andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'USER_CREATED' AND username = 'audit-reader'",
                Integer.class)).isEqualTo(1);

        // API: фильтр по пользователю и действию; только ADMIN
        mockMvc.perform(get("/api/admin/audit").param("username", "audit-lib").param("action", "LOAN_ISSUED")
                        .with(as("audit-admin", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].entityId").value(String.valueOf(loanId)))
                .andExpect(jsonPath("$.content[*].action", everyItem(is("LOAN_ISSUED"))));
        mockMvc.perform(get("/api/admin/audit").param("from", "2000-01-01").param("to", "2000-01-31")
                        .with(as("audit-admin", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/admin/audit").param("from", "2026-02-01").param("to", "2026-01-01")
                        .with(as("audit-admin", "ADMIN")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/audit").param("size", "500").with(as("audit-admin", "ADMIN")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/audit").with(as("audit-lib", "LIBRARIAN"))).andExpect(status().isForbidden());
        // ошибки параметров — ProblemDetail на русском и с requestId
        mockMvc.perform(get("/api/admin/audit").param("action", "UNKNOWN").with(as("audit-admin", "ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("'action'")))
                .andExpect(jsonPath("$.requestId").exists());
        mockMvc.perform(get("/api/reports/fines").with(as("audit-lib", "LIBRARIAN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Обязательный параметр 'year' не передан"))
                .andExpect(jsonPath("$.requestId").exists());

        // страница журнала: админ видит записи, библиотекарь — 403
        mockMvc.perform(get("/admin/audit").param("action", "BOOK_DELETED").with(user("web-admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Удалена книга «Effective Java»")));
        mockMvc.perform(get("/admin/audit").with(user("web-lib").roles("LIBRARIAN"))).andExpect(status().isForbidden());
    }
}
