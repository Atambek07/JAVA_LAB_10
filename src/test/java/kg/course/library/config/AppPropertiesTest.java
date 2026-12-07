package kg.course.library.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР 9, задание 4: связывание и проверка {@link AppProperties}. Контекст поднимается только с записью
 * свойств — так видно, что неверное значение останавливает старт с понятным сообщением.
 */
class AppPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(AppProperties.class)
    static class Config {
    }

    /** Полный корректный набор параметров — как в application.properties. */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class,
                    ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class)
            .withPropertyValues(
                    "app.jwt.secret=test-only-jwt-secret-0123456789-abcdefghij",
                    "app.jwt.access-ttl=15m",
                    "app.jwt.refresh-ttl=7d",
                    "app.admin.username=admin",
                    "app.admin.password=Admin12345",
                    "app.openlibrary.base-url=https://openlibrary.org",
                    "app.openlibrary.connect-timeout=2s",
                    "app.openlibrary.read-timeout=3s",
                    "app.openlibrary.cache-ttl=10m",
                    "app.openlibrary.batch-timeout=5s",
                    "app.openlibrary.retry-delay=500ms",
                    "app.storage.dir=./storage",
                    "app.reports.overdue-cron=0 0 8 * * *",
                    "app.notifications.due-soon-cron=0 0 9 * * *",
                    "app.reservations.hold-days=3",
                    "app.reservations.expiry-cron=0 0 1 * * *");

    @Test
    void bindsAllParameters() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            AppProperties props = context.getBean(AppProperties.class);
            assertThat(props.jwt().accessTtl()).isEqualTo(Duration.ofMinutes(15));
            assertThat(props.jwt().refreshTtl()).isEqualTo(Duration.ofDays(7));
            assertThat(props.admin().username()).isEqualTo("admin");
            assertThat(props.openlibrary().baseUrl()).isEqualTo("https://openlibrary.org");
            assertThat(props.openlibrary().retryDelay()).isEqualTo(Duration.ofMillis(500));
            assertThat(props.storage().dir().getFileName()).isEqualTo(Path.of("storage"));
            assertThat(props.reports().overdueCron()).isEqualTo("0 0 8 * * *");
            assertThat(props.notifications().dueSoonCron()).isEqualTo("0 0 9 * * *");
            assertThat(props.reservations().holdDays()).isEqualTo(3);
            // секреты не попадают в toString (журнал, сообщения об ошибках)
            assertThat(props.toString()).doesNotContain("test-only-jwt-secret").doesNotContain("Admin12345");
        });
    }

    @Test
    void missingJwtSecret_failsWithParameterAndVariableName() {
        runner.withPropertyValues("app.jwt.secret=").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining("app.jwt")
                    .hasMessageContaining("secret")
                    .hasMessageContaining("JWT_SECRET");
        });
    }

    @Test
    void shortJwtSecret_fails() {
        runner.withPropertyValues("app.jwt.secret=short-secret-value").run(context ->
                assertThat(context.getStartupFailure()).rootCause()
                        .hasMessageContaining("не короче 32 символов")
                        // слабый секрет не печатается в сообщении об ошибке
                        .hasMessageNotContaining("short-secret-value"));
    }

    @Test
    void blankAdminPassword_fails() {
        runner.withPropertyValues("app.admin.password= ").run(context ->
                assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("ADMIN_PASSWORD"));
    }

    @Test
    void invalidCron_fails() {
        runner.withPropertyValues("app.reports.overdue-cron=каждый день").run(context ->
                assertThat(context.getStartupFailure()).rootCause()
                        .hasMessageContaining("app.reports")
                        .hasMessageContaining("cron"));
    }

    @Test
    void invalidUrlAndTooShortTimeout_fail() {
        runner.withPropertyValues("app.openlibrary.base-url=not a url", "app.openlibrary.read-timeout=1ms")
                .run(context -> assertThat(context.getStartupFailure()).rootCause()
                        .hasMessageContaining("baseUrl")
                        .hasMessageContaining("readTimeout"));
    }
}
