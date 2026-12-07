package kg.course.library.security;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import kg.course.library.entity.ReaderCategory;
import kg.course.library.entity.Reader;
import kg.course.library.repository.ReaderRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР 6, задания 1–3, 5, 6, 8 и доп. задание: сквозные сценарии с настоящими
 * JWT (выпуск через /api/auth/login, проверка фильтром resource server).
 * Каждый тест создаёт пользователей со случайными именами — тесты независимы.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final String PASSWORD = "Secret123";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private JwtDecoder jwtDecoder;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ReaderRepository readerRepository;

    // ------------------------------------------------------------------
    // Задание 1: администратор при старте, пароли только хешем
    // ------------------------------------------------------------------

    @Test
    void adminCreatedOnStartup_passwordStoredAsBcryptHash() {
        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE username = ? AND role = 'ADMIN'",
                String.class, System.getenv("ADMIN_USERNAME"));
        assertThat(hash).startsWith("$2").isNotEqualTo(System.getenv("ADMIN_PASSWORD"));
    }

    // ------------------------------------------------------------------
    // Задание 2: регистрация
    // ------------------------------------------------------------------

    @Test
    void register_createsReaderAndReaderUser() throws Exception {
        String username = uniqueName();
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(username, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.role").value("READER"))
                .andExpect(jsonPath("$.cardNumber", startsWith("R-")));

        String card = jdbc.queryForObject("SELECT card_number FROM users WHERE username = ?", String.class, username);
        assertThat(jdbc.queryForObject("SELECT full_name FROM readers WHERE card_number = ?", String.class, card))
                .isEqualTo("Тестовый Читатель");
        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE username = ?", String.class, username))
                .startsWith("$2").doesNotContain(PASSWORD);
    }

    @ParameterizedTest
    @ValueSource(strings = {"short1", "onlyletters", "1234567890", ""})
    void register_weakPassword_returns400(String password) throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(uniqueName(), password)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[*].field", hasItem("password")));
    }

    @Test
    void register_cyrillicPasswordOver72Bytes_returns400OnPasswordField() throws Exception {
        String password = "пароль".repeat(6) + "1"; // 37 символов, 73 байта UTF-8
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(uniqueName(), password)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("password")));

        String fits = "пароль".repeat(5) + "123456"; // 36 символов, 66 байт — допустимо
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(uniqueName(), fits)))
                .andExpect(status().isCreated());
    }

    @Test
    void login_passwordOver72Bytes_returns401NotBadRequest() throws Exception {
        String username = uniqueName();
        register(username);
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(username, "a1".repeat(40))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Неверное имя пользователя или пароль"));
    }

    @Test
    void newReaderWithTakenCardNumber_isRejected_notMergedOverExisting() {
        // Reader реализует Persistable: save нового объекта — INSERT, а не merge поверх чужого читателя
        assertThatThrownBy(() -> readerRepository.saveAndFlush(
                new Reader("R-00001", "Захватчик", ReaderCategory.GUEST)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("SELECT full_name FROM readers WHERE card_number = 'R-00001'", String.class))
                .isEqualTo("Нуртилек Калыгулов");
    }

    @Test
    void register_takenUsername_returns409_andNoExtraReader() throws Exception {
        String username = uniqueName();
        register(username);
        Integer readersBefore = jdbc.queryForObject("SELECT count(*) FROM readers", Integer.class);

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(username, PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM readers", Integer.class)).isEqualTo(readersBefore);
    }

    @Test
    void admin_createsLibrarian_whoCanLogInAndManageReaders() throws Exception {
        String admin = accessToken(System.getenv("ADMIN_USERNAME"), System.getenv("ADMIN_PASSWORD"));
        String librarian = uniqueName();

        mockMvc.perform(post("/api/admin/librarians").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(librarian, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("LIBRARIAN"))
                .andExpect(jsonPath("$.cardNumber").doesNotExist());

        mockMvc.perform(get("/api/readers").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(librarian, PASSWORD)))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------
    // Задание 3: вход и содержимое токена
    // ------------------------------------------------------------------

    @Test
    void login_validCredentials_returnsTokenWithClaims() throws Exception {
        String username = uniqueName();
        String card = register(username);

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(username, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.refreshExpiresIn").value(604800));

        Jwt jwt = jwtDecoder.decode(accessToken(username, PASSWORD));
        assertThat(jwt.getSubject()).isEqualTo(username);
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("READER");
        assertThat(jwt.getClaimAsString("cardNumber")).isEqualTo(card);
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void login_wrongPasswordAndUnknownUser_giveIdenticalResponse401() throws Exception {
        String username = uniqueName();
        register(username);

        // ЛР 9: одинаковый X-Request-Id — иначе ответы различались бы только свойством requestId
        String wrongPassword = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Request-Id", "same-login-check")
                        .content(loginJson(username, "Wrong12345")))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String unknownUser = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Request-Id", "same-login-check")
                        .content(loginJson("nobody-" + username, "Wrong12345")))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(unknownUser).isEqualTo(wrongPassword);
        assertThat((String) JsonPath.read(wrongPassword, "$.detail")).isEqualTo("Неверное имя пользователя или пароль");
    }

    @Test
    void validToken_opensMeEndpoints() throws Exception {
        String username = uniqueName();
        String card = register(username);
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(username, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cardNumber").value(card))
                .andExpect(jsonPath("$.fullName").value("Тестовый Читатель"));
    }

    // ------------------------------------------------------------------
    // Задание 6: 401 — нет токена, истёк, чужая подпись, мусор
    // ------------------------------------------------------------------

    @Test
    void noToken_returns401ProblemJson() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.instance").value("/api/me"));
    }

    @Test
    void expiredToken_returns401() throws Exception {
        Instant past = Instant.now().minus(Duration.ofHours(2));
        String expired = sign(jwtEncoder, past, past.plus(Duration.ofMinutes(15)));
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void tokenSignedWithForeignKey_returns401() throws Exception {
        byte[] foreignKey = "another-secret-key-of-at-least-32-bytes!!".getBytes(StandardCharsets.UTF_8);
        JwtEncoder foreign = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(foreignKey, "HmacSHA256")));
        Instant now = Instant.now();
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + sign(foreign, now, now.plusSeconds(900))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void malformedToken_returns401() throws Exception {
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------
    // Задание 5: читатель и чужая выдача
    // ------------------------------------------------------------------

    @Test
    void reader_seesOwnLoan_butGets403ForForeignLoan() throws Exception {
        String owner = uniqueName();
        String stranger = uniqueName();
        String ownerCard = register(owner);
        register(stranger);
        String admin = accessToken(System.getenv("ADMIN_USERNAME"), System.getenv("ADMIN_PASSWORD"));

        MvcResult issued = mockMvc.perform(post("/api/loans").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"%s\",\"isbn\":\"9785446111012\"}".formatted(ownerCard)))
                .andExpect(status().isCreated())
                .andReturn();
        Number loanId = JsonPath.read(issued.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/loans/" + loanId).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(owner, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cardNumber").value(ownerCard));
        mockMvc.perform(get("/api/loans/" + loanId).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(stranger, PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
        mockMvc.perform(get("/api/me/loans").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(owner, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(loanId));
    }

    // ------------------------------------------------------------------
    // Доп. задание: refresh и logout
    // ------------------------------------------------------------------

    @Test
    void refresh_issuesNewPair_andOldRefreshTokenBecomesInvalid() throws Exception {
        String username = uniqueName();
        register(username);
        String firstRefresh = JsonPath.read(login(username), "$.refreshToken");

        String second = refresh(firstRefresh, 200);
        String secondRefresh = JsonPath.read(second, "$.refreshToken");
        assertThat(secondRefresh).isNotEqualTo(firstRefresh);
        assertThat((String) JsonPath.read(second, "$.accessToken")).isNotBlank();

        refresh(firstRefresh, 401); // использованный токен больше не работает
        refresh(secondRefresh, 200);
        // в БД лежит только хеш: сырой токен не найти
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE token_hash = ?",
                Integer.class, secondRefresh)).isZero();
    }

    @Test
    void logout_revokesAllRefreshTokens() throws Exception {
        String username = uniqueName();
        register(username);
        String session1 = login(username);
        String session2 = login(username);

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.read(session1, "$.accessToken")))
                .andExpect(status().isNoContent());

        refresh(JsonPath.read(session1, "$.refreshToken"), 401);
        refresh(JsonPath.read(session2, "$.refreshToken"), 401);
    }

    @Test
    void refresh_unknownToken_returns401() throws Exception {
        String body = refresh("unknown-token", 401);
        assertThat((String) JsonPath.read(body, "$.detail")).isEqualTo("Токен обновления недействителен или истёк");
    }

    // ------------------------------------------------------------------
    // Вспомогательные методы
    // ------------------------------------------------------------------

    private static String uniqueName() {
        return "u" + UUID.randomUUID().toString().substring(0, 12);
    }

    private static String registerJson(String username, String password) {
        return """
                {"username":"%s","password":"%s","fullName":"Тестовый Читатель","category":"STUDENT"}
                """.formatted(username, password);
    }

    private static String loginJson(String username, String password) {
        return "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password);
    }

    /** Регистрирует читателя и возвращает номер его билета. */
    private String register(String username) throws Exception {
        String body = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(username, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.cardNumber");
    }

    private String login(String username) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(username, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String accessToken(String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.accessToken");
    }

    private String refresh(String refreshToken, int expectedStatus) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(refreshToken)))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** Токен читателя R-00001 с заданными iat/exp, подписанный указанным кодировщиком. */
    private static String sign(JwtEncoder encoder, Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("someone").claim("roles", List.of("READER")).claim("cardNumber", "R-00001")
                .issuedAt(issuedAt).expiresAt(expiresAt).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
