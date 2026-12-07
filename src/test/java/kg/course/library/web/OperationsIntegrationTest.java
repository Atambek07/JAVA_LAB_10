package kg.course.library.web;

import kg.course.library.service.OpenLibraryHealthIndicator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР 9: эксплуатационные функции на PostgreSQL (Testcontainers) через MockMvc.
 * Задание 5 — Actuator: health без деталей для всех, детали для ADMIN, пробы, info.
 * Open Library не вызывается: индикатор заменён заглушкой.
 */
@SpringBootTest
@AutoConfigureMockMvc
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
}
