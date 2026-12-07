package kg.course.library.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * ЛР 9, задание 5: состояние внешнего сервиса Open Library в {@code /actuator/health}
 * (составляющая {@code openLibrary} — имя бина без суффикса {@code HealthIndicator}).
 * <p>
 * Запрос {@code HEAD /} тем же {@code RestClient}, что и у {@link OpenLibraryClient}
 * (базовый адрес и тайм-ауты из {@code AppProperties}). Ответ сервиса, кроме 5xx, — UP;
 * 5xx, тайм-аут, нет соединения — DOWN. В деталях — время ответа. В группу readiness
 * индикатор не входит (application.properties), поэтому на готовность приложения не влияет.
 * </p>
 */
@Component
public class OpenLibraryHealthIndicator implements HealthIndicator {

    /** Результат проверки живёт 30 с: частые запросы /actuator/health не превращаются в поток запросов к Open Library. */
    static final long CACHE_NANOS = 30_000_000_000L;

    private final RestClient restClient;
    private volatile Health cached;
    private volatile long cachedAt;

    public OpenLibraryHealthIndicator(@Qualifier("openLibraryRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public Health health() {
        Health last = cached;
        if (last != null && System.nanoTime() - cachedAt < CACHE_NANOS) {
            return last;
        }
        Health fresh = check();
        cachedAt = System.nanoTime();
        cached = fresh;
        return fresh;
    }

    private Health check() {
        long start = System.nanoTime();
        try {
            int status = restClient.head().uri("/").retrieve().toBodilessEntity().getStatusCode().value();
            return Health.up().withDetail("status", status).withDetail("responseTimeMs", elapsedMillis(start)).build();
        } catch (RestClientResponseException e) {
            // сервис ответил: 4xx — он жив, 5xx — неисправен
            Health.Builder builder = e.getStatusCode().is5xxServerError() ? Health.down() : Health.up();
            return builder.withDetail("status", e.getStatusCode().value())
                    .withDetail("responseTimeMs", elapsedMillis(start)).build();
        } catch (RestClientException e) {
            return Health.down()
                    .withDetail("error", e.getMostSpecificCause().getClass().getSimpleName())
                    .withDetail("responseTimeMs", elapsedMillis(start)).build();
        }
    }

    private static long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
