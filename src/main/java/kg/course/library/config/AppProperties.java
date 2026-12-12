package kg.course.library.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.URL;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;
import java.time.Duration;

/**
 * ЛР 9, задание 4: все параметры приложения из ЛР 6–8 в одной типизированной записи.
 * <p>
 * Значения связываются из {@code app.*} (application.properties, профили, переменные окружения)
 * и проверяются при старте ({@code @Validated}): при нарушении контекст не поднимается,
 * а Spring Boot печатает имя параметра, значение и причину.
 * </p>
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Admin admin,
        @Valid @NotNull OpenLibrary openlibrary,
        @Valid @NotNull Storage storage,
        @Valid @NotNull Reports reports,
        @Valid @NotNull Notifications notifications,
        @Valid @NotNull Reservations reservations,
        // демо-данные для живого стенда: задаются только в профиле demo, без него null
        @Valid Demo demo) {

    /** ЛР 6: подпись JWT и время жизни токенов. */
    public record Jwt(
            @NotBlank(message = "задайте переменную окружения JWT_SECRET")
            String secret,
            @NotNull @DurationMin(minutes = 1) @DurationMax(hours = 24) Duration accessTtl,
            @NotNull @DurationMin(minutes = 1) @DurationMax(days = 90) Duration refreshTtl) {

        /**
         * Длина проверяется методом, а не {@code @Size} на поле: в отчёте о неудачном старте Spring Boot
         * печатает отклонённое значение — здесь это {@code false}, а не сам (пусть и слабый) секрет.
         */
        @AssertTrue(message = "JWT_SECRET должен быть не короче 32 символов")
        public boolean isSecretLongEnough() {
            return secret == null || secret.isBlank() || secret.length() >= 32;
        }

        /** Секрет не попадает в журнал и сообщения об ошибках. */
        @Override
        public String toString() {
            return "Jwt[secret=***, accessTtl=" + accessTtl + ", refreshTtl=" + refreshTtl + "]";
        }
    }

    /** ЛР 6: администратор, создаваемый при первом старте. */
    public record Admin(
            @NotBlank(message = "задайте переменную окружения ADMIN_USERNAME") String username,
            @NotBlank(message = "задайте переменную окружения ADMIN_PASSWORD") String password) {

        @Override
        public String toString() {
            return "Admin[username=" + username + ", password=***]";
        }
    }

    /** ЛР 7: внешний сервис Open Library. */
    public record OpenLibrary(
            @NotBlank @URL String baseUrl,
            @NotNull @DurationMin(millis = 100) @DurationMax(seconds = 30) Duration connectTimeout,
            @NotNull @DurationMin(millis = 100) @DurationMax(seconds = 60) Duration readTimeout,
            @NotNull @DurationMin(seconds = 1) @DurationMax(days = 1) Duration cacheTtl,
            @NotNull @DurationMin(millis = 100) @DurationMax(minutes = 1) Duration batchTimeout,
            @NotNull @DurationMin(millis = 1) @DurationMax(seconds = 5) Duration retryDelay) {
    }

    /** ЛР 7: каталог обложек и отчётов (вне ресурсов приложения). */
    public record Storage(@NotNull Path dir) {
    }

    /** ЛР 7: расписание отчёта о просрочках. */
    public record Reports(@NotBlank String overdueCron) {

        @AssertTrue(message = "неверное cron-выражение Spring (сек мин час день месяц день_недели)")
        public boolean isOverdueCronValid() {
            return overdueCron == null || CronExpression.isValidExpression(overdueCron);
        }
    }

    /** ЛР 10, задание 1: срок закрепления книги за читателем из очереди и расписание снятия истёкших. */
    public record Reservations(
            @Min(1) @Max(30) int holdDays,
            @NotBlank String expiryCron) {

        @AssertTrue(message = "неверное cron-выражение Spring (сек мин час день месяц день_недели)")
        public boolean isExpiryCronValid() {
            return expiryCron == null || CronExpression.isValidExpression(expiryCron);
        }
    }

    /** ЛР 8: расписание напоминаний читателям о сроке возврата. */
    public record Notifications(@NotBlank String dueSoonCron) {

        @AssertTrue(message = "неверное cron-выражение Spring (сек мин час день месяц день_недели)")
        public boolean isDueSoonCronValid() {
            return dueSoonCron == null || CronExpression.isValidExpression(dueSoonCron);
        }
    }

    /** Профиль demo: пароль демо-учёток (DEMO_PASSWORD) и расписание восстановления демо-состояния. */
    public record Demo(
            @NotBlank(message = "задайте переменную окружения DEMO_PASSWORD") String password,
            @NotBlank String restoreCron) {

        @AssertTrue(message = "неверное cron-выражение Spring (сек мин час день месяц день_недели)")
        public boolean isRestoreCronValid() {
            return restoreCron == null || CronExpression.isValidExpression(restoreCron);
        }

        @Override
        public String toString() {
            return "Demo[password=***, restoreCron=" + restoreCron + "]";
        }
    }
}
