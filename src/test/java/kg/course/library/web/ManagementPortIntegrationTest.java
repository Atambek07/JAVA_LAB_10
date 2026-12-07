package kg.course.library.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР 9, задание 5 (решение пользователя): Actuator на отдельном порту управления, как в профиле prod.
 * Настоящий сервер на случайных портах: проверяется, что /actuator есть только на порту управления
 * и что правила Spring Security действуют и там.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0",
                "management.endpoints.web.exposure.include=health,info,metrics,prometheus"})
class ManagementPortIntegrationTest {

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

    @LocalServerPort
    int serverPort;
    @LocalManagementPort
    int managementPort;

    private final HttpClient http = HttpClient.newHttpClient();

    HttpResponse<String> get(int port, String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void probes_onManagementPort() throws Exception {
        assertThat(managementPort).isNotEqualTo(serverPort);
        HttpResponse<String> liveness = get(managementPort, "/actuator/health/liveness");
        assertThat(liveness.statusCode()).isEqualTo(200);
        assertThat(liveness.body()).contains("\"status\":\"UP\"");
        assertThat(get(managementPort, "/actuator/health/readiness").statusCode()).isEqualTo(200);
    }

    @Test
    void securityRulesApplyOnManagementPort() throws Exception {
        HttpResponse<String> metrics = get(managementPort, "/actuator/metrics");
        assertThat(metrics.statusCode()).isEqualTo(401);
        assertThat(metrics.headers().firstValue("Content-Type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("application/problem+json"));
    }

    @Test
    void noActuatorOnApplicationPort() throws Exception {
        assertThat(get(serverPort, "/actuator/health/liveness").statusCode()).isEqualTo(404);
    }

    /** ЛР 9, доп. задание: Prometheus опрашивает порт управления без токена. */
    @Test
    void prometheus_openOnManagementPort() throws Exception {
        HttpResponse<String> scrape = get(managementPort, "/actuator/prometheus");
        assertThat(scrape.statusCode()).isEqualTo(200);
        assertThat(scrape.body())
                .contains("library_loans_issued_total{category=\"STUDENT\"}")
                .contains("library_loans_rejected_total{reason=\"limit\"}")
                .contains("library_loans_active")
                .contains("http_server_requests_seconds_bucket");
        // остальные конечные точки на том же порту по-прежнему только для ADMIN
        assertThat(get(managementPort, "/actuator/info").statusCode()).isEqualTo(401);
    }

    @Test
    void prometheus_notOpenOnApplicationPort() throws Exception {
        // на основном порту правило «без токена» не действует: Spring Security требует ADMIN раньше,
        // чем выясняется, что /actuator здесь вообще нет
        assertThat(get(serverPort, "/actuator/prometheus").statusCode()).isEqualTo(401);
    }
}
