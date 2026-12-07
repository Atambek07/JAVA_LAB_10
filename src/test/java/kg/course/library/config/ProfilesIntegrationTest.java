package kg.course.library.config;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР 9, задание 3: профили dev и prod. Каждый вложенный класс поднимает контекст со своим профилем
 * на PostgreSQL в Testcontainers и проверяет вывод SQL, уровень журнала и Swagger.
 */
class ProfilesIntegrationTest {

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

    /** Без SPRING_PROFILES_ACTIVE действует профиль по умолчанию dev. */
    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    class DefaultIsDev {

        @Autowired
        Environment env;
        @Autowired
        MockMvc mockMvc;

        @Test
        void devProfile_showsSql_debugLogs_andSwagger() throws Exception {
            assertThat(env.getActiveProfiles()).isEmpty();
            assertThat(env.getDefaultProfiles()).containsExactly("dev");
            assertThat(env.getProperty("spring.jpa.show-sql", Boolean.class)).isTrue();
            assertThat(env.getProperty("logging.level.kg.course.library")).isEqualTo("debug");
            // ЛР 9, задание 8: корректная остановка с ожиданием 20 с (общая настройка для всех профилей)
            assertThat(env.getProperty("server.shutdown")).isEqualTo("graceful");
            assertThat(env.getProperty("spring.lifecycle.timeout-per-shutdown-phase")).isEqualTo("20s");
            mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
            mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles("prod")
    class Prod {

        @Autowired
        Environment env;
        @Autowired
        MockMvc mockMvc;

        @Test
        void prodProfile_hidesSql_infoLogs_noSwagger() throws Exception {
            assertThat(env.getActiveProfiles()).containsExactly("prod");
            assertThat(env.getProperty("spring.jpa.show-sql", Boolean.class)).isFalse();
            assertThat(env.getProperty("logging.level.kg.course.library")).isEqualTo("info");
            // ЛР 9, задание 7: журнал в формате JSON (ECS)
            assertThat(env.getProperty("logging.structured.format.console")).isEqualTo("ecs");
            mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
            mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
        }
    }
}
