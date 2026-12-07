package kg.course.library.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.ConnectException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** ЛР 9, задание 5: состояние Open Library для /actuator/health (внешний сервис заменён MockRestServiceServer). */
class OpenLibraryHealthIndicatorTest {

    private MockRestServiceServer server;
    private OpenLibraryHealthIndicator indicator;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        server = MockRestServiceServer.bindTo(builder).build();
        indicator = new OpenLibraryHealthIndicator(builder.build());
    }

    @Test
    void up_withResponseTime() {
        server.expect(requestTo("https://openlibrary.org/")).andExpect(method(HttpMethod.HEAD)).andRespond(withSuccess());

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("status", 200).containsKey("responseTimeMs");
        server.verify();
    }

    @Test
    void clientError_meansServiceIsAlive() {
        server.expect(requestTo("https://openlibrary.org/")).andRespond(withStatus(HttpStatus.METHOD_NOT_ALLOWED));

        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
    }

    @Test
    void serverError_isDown() {
        server.expect(requestTo("https://openlibrary.org/")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry("status", 503).containsKey("responseTimeMs");
    }

    @Test
    void noConnection_isDown_withErrorType() {
        server.expect(requestTo("https://openlibrary.org/")).andRespond(withException(new ConnectException("refused")));

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry("error", "ConnectException").containsKey("responseTimeMs");
    }

    @Test
    void resultIsCached_secondCallDoesNotHitOpenLibrary() {
        server.expect(org.springframework.test.web.client.ExpectedCount.once(), requestTo("https://openlibrary.org/"))
                .andRespond(withSuccess());

        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
        server.verify();
    }
}
