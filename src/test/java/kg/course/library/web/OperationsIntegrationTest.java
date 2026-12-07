package kg.course.library.web;

import kg.course.library.service.OpenLibraryHealthIndicator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР 9: эксплуатационные функции на PostgreSQL (Testcontainers) через MockMvc.
 * Задание 5 — Actuator: health без деталей для всех, детали для ADMIN, пробы, info.
 * Open Library не вызывается: индикатор заменён заглушкой.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class OperationsIntegrationTest {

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

    @MockitoBean
    OpenLibraryHealthIndicator openLibraryHealth;
    /** Actuator вызывает health(includeDetails) — у заглушки подменяются оба метода. */
    void openLibrary(Health health) {
        when(openLibraryHealth.health()).thenReturn(health);
        when(openLibraryHealth.health(anyBoolean())).thenReturn(health);
    }

    static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(token -> token.subject("ops-" + role.toLowerCase()).claim("roles", List.of(role)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    // ------------------------------------------------------------------
    // Задание 5: health, пробы, info
    // ------------------------------------------------------------------

    @Test
    void health_anonymous_statusOnly() throws Exception {
        openLibrary(Health.up().withDetail("responseTimeMs", 42).build());

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void health_admin_seesComponentsAndOpenLibraryResponseTime() throws Exception {
        openLibrary(Health.up().withDetail("responseTimeMs", 42).build());

        mockMvc.perform(get("/actuator/health").with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.openLibrary.status").value("UP"))
                .andExpect(jsonPath("$.components.openLibrary.details.responseTimeMs").value(42));
    }

    @Test
    void health_librarian_noDetails() throws Exception {
        openLibrary(Health.up().build());

        mockMvc.perform(get("/actuator/health").with(as("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void openLibraryDown_overallDown_butReadinessUp() throws Exception {
        openLibrary(Health.down().withDetail("error", "ConnectException").build());

        mockMvc.perform(get("/actuator/health")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"));
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void readiness_admin_includesDbButNotOpenLibrary() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness").with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.readinessState.status").value("UP"))
                .andExpect(jsonPath("$.components.openLibrary").doesNotExist());
    }

    @Test
    void info_admin_showsBuildVersionAndTime() throws Exception {
        mockMvc.perform(get("/actuator/info").with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.build.version").value("1.0-SNAPSHOT"))
                .andExpect(jsonPath("$.build.time", notNullValue()));
    }

    @Test
    void actuatorDenied_isProblemDetail_notLoginRedirect() throws Exception {
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/actuator/metrics").with(as("READER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail", not("")));
    }

    // ------------------------------------------------------------------
    // Задание 6: метрики выдач в /actuator/metrics/{name}
    // ------------------------------------------------------------------

    @Test
    void loanMetrics_visibleInActuator() throws Exception {
        long lastLoanId = jdbc.queryForObject("SELECT coalesce(max(id), 0) FROM loans", Long.class);
        try {
            // TEACHER: выдача проходит → library.loans.issued{category=TEACHER}
            mockMvc.perform(post("/api/loans").with(as("LIBRARIAN")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"cardNumber\":\"R-00003\",\"isbn\":\"9785446111012\"}"))
                    .andExpect(status().isCreated());
            // GUEST: лимит 1 книга — вторая выдача точно получает отказ «limit»
            for (String isbn : new String[]{"9785446109149", "9785446111012"}) {
                mockMvc.perform(post("/api/loans").with(as("LIBRARIAN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"R-00002\",\"isbn\":\"" + isbn + "\"}"));
            }

            mockMvc.perform(get("/actuator/metrics/library.loans.issued").param("tag", "category:TEACHER").with(as("ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("library.loans.issued"))
                    .andExpect(jsonPath("$.measurements[0].statistic").value("COUNT"))
                    .andExpect(jsonPath("$.measurements[0].value", greaterThanOrEqualTo(1.0)));
            // без фильтра видны все значения тега category
            mockMvc.perform(get("/actuator/metrics/library.loans.issued").with(as("ADMIN")))
                    .andExpect(jsonPath("$.availableTags[0].tag").value("category"))
                    .andExpect(jsonPath("$.availableTags[0].values.length()").value(3));
            mockMvc.perform(get("/actuator/metrics/library.loans.rejected").param("tag", "reason:limit").with(as("ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.measurements[0].value", greaterThanOrEqualTo(1.0)));

            Long active = jdbc.queryForObject("SELECT count(*) FROM loans WHERE returned_on IS NULL", Long.class);
            mockMvc.perform(get("/actuator/metrics/library.loans.active").with(as("ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.measurements[0].statistic").value("VALUE"))
                    .andExpect(jsonPath("$.measurements[0].value").value(active.doubleValue()));
        } finally {
            jdbc.update("DELETE FROM loans WHERE id > ?", lastLoanId);
        }
    }

    // ------------------------------------------------------------------
    // Задание 7: X-Request-Id, requestId в ProblemDetail, журнал запросов
    // ------------------------------------------------------------------

    static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @Test
    void requestId_generatedWhenAbsent() throws Exception {
        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", matchesPattern(UUID_PATTERN)));
    }

    @Test
    void requestId_takenFromHeader_andAddedToProblemDetail() throws Exception {
        mockMvc.perform(get("/api/books/9780000000000").header("X-Request-Id", "lab9-check-001"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Request-Id", "lab9-check-001"))
                .andExpect(jsonPath("$.requestId").value("lab9-check-001"));
    }

    @Test
    void requestId_inSecurityRejections_andValidationErrors() throws Exception {
        MvcResult unauthorized = mockMvc.perform(get("/api/readers")).andExpect(status().isUnauthorized()).andReturn();
        assertThat(unauthorized.getResponse().getContentAsString())
                .contains("\"requestId\":\"" + unauthorized.getResponse().getHeader("X-Request-Id") + "\"");

        mockMvc.perform(get("/api/readers").with(as("READER")).header("X-Request-Id", "rid-403"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.requestId").value("rid-403"));

        mockMvc.perform(post("/api/loans").with(as("LIBRARIAN")).header("X-Request-Id", "rid-400")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.requestId").value("rid-400"));
    }

    @Test
    void unsafeRequestId_isReplaced() throws Exception {
        mockMvc.perform(get("/api/books").header("X-Request-Id", "fake\nINFO forged line"))
                .andExpect(header().string("X-Request-Id", matchesPattern(UUID_PATTERN)));
        mockMvc.perform(get("/api/books").header("X-Request-Id", "x".repeat(65)))
                .andExpect(header().string("X-Request-Id", matchesPattern(UUID_PATTERN)));
    }

    @Test
    void accessLog_oneLinePerRequest_withUserAndRequestId(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/readers").with(as("LIBRARIAN")).header("X-Request-Id", "rid-log-1"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/readers").header("X-Request-Id", "rid-log-2"))
                .andExpect(status().isUnauthorized());

        assertThat(output.getOut()).containsPattern("GET /api/readers 200 \\d+ ms requestId=rid-log-1 user=ops-librarian")
                .containsPattern("GET /api/readers 401 \\d+ ms requestId=rid-log-2 user=-");
        assertThat(output.getOut().lines().filter(line -> line.contains("requestId=rid-log-1 "))).hasSize(1);
    }

    @Test
    void secretsNeverLogged(CapturedOutput output) throws Exception {
        String token = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJsZWFrIn0.c2VjcmV0LXNpZ25hdHVyZS12YWx1ZQ";
        mockMvc.perform(get("/api/readers").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody\",\"password\":\"VerySecret-Pass-777\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/books").param("password", "QuerySecret-888"))
                .andExpect(status().isOk());

        assertThat(output.getAll())
                .contains("POST /api/auth/login 401")
                .doesNotContain(token)
                .doesNotContain("c2VjcmV0LXNpZ25hdHVyZS12YWx1ZQ")
                .doesNotContain("VerySecret-Pass-777")
                .doesNotContain("QuerySecret-888");
    }

    /** Доп. задание: в dev (общий порт) prometheus не открыт; без токена правило порта управления не срабатывает. */
    @Test
    void prometheus_notExposedOnApplicationPortInDev() throws Exception {
        mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/prometheus").with(as("ADMIN"))).andExpect(status().isNotFound());
    }
}
