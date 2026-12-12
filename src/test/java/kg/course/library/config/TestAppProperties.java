package kg.course.library.config;

import java.nio.file.Path;
import java.time.Duration;

/** ЛР 9: AppProperties для модульных тестов, которые создают сервисы без Spring (значения как в application.properties). */
public final class TestAppProperties {

    private TestAppProperties() {
    }

    public static AppProperties defaults() {
        return of(Path.of("./storage"), Duration.ofSeconds(5));
    }

    public static AppProperties withStorage(Path storageDir) {
        return of(storageDir, Duration.ofSeconds(5));
    }

    public static AppProperties withBatchTimeout(Duration batchTimeout) {
        return of(Path.of("./storage"), batchTimeout);
    }

    private static AppProperties of(Path storageDir, Duration batchTimeout) {
        return new AppProperties(
                new AppProperties.Jwt("test-only-jwt-secret-0123456789-abcdefghij", Duration.ofMinutes(15), Duration.ofDays(7)),
                new AppProperties.Admin("admin", "Admin12345"),
                new AppProperties.OpenLibrary("https://openlibrary.org", Duration.ofSeconds(2), Duration.ofSeconds(3),
                        Duration.ofMinutes(10), batchTimeout, Duration.ofMillis(500)),
                new AppProperties.Storage(storageDir),
                new AppProperties.Reports("0 0 8 * * *"),
                new AppProperties.Notifications("0 0 9 * * *"),
                new AppProperties.Reservations(3, "0 0 1 * * *"),
                null);
    }
}
