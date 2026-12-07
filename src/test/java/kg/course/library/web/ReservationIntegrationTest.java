package kg.course.library.web;

import com.jayway.jsonpath.JsonPath;
import kg.course.library.service.DueSoonNotifier;
import kg.course.library.service.ReservationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР 10, задание 1: сценарий «возврат — закрепление — выдача» на PostgreSQL (Testcontainers) через REST.
 * Книга «Война и мир» (9785170906302) — один экземпляр. Уведомление о закреплении проверяется по вызову
 * {@link SimpMessagingTemplate#convertAndSendToUser} (шпион настоящего бина).
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReservationIntegrationTest {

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

    static final String ISBN = "9785170906302";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ReservationService reservationService;
    @MockitoSpyBean
    SimpMessagingTemplate messaging;

    static JwtRequestPostProcessor librarian() {
        return jwt().jwt(t -> t.subject("res-librarian").claim("roles", List.of("LIBRARIAN")))
                .authorities(new SimpleGrantedAuthority("ROLE_LIBRARIAN"));
    }

    static JwtRequestPostProcessor reader(String username, String card) {
        return jwt().jwt(t -> t.subject(username).claim("roles", List.of("READER")).claim("cardNumber", card))
                .authorities(new SimpleGrantedAuthority("ROLE_READER"));
    }

    @BeforeEach
    void accounts() {
        // учётные записи нужны, чтобы уведомление нашло получателя по номеру билета
        jdbc.update("INSERT INTO users (username, password_hash, role, card_number) VALUES ('res-guest', 'x', 'READER', 'R-00002')");
        jdbc.update("INSERT INTO users (username, password_hash, role, card_number) VALUES ('res-teacher', 'x', 'READER', 'R-00003')");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM reservations");
        jdbc.update("DELETE FROM loans");
        jdbc.update("DELETE FROM users WHERE username LIKE 'res-%'");
    }

    long issue(String card, String isbn) throws Exception {
        String body = mockMvc.perform(post("/api/loans").with(librarian()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"" + card + "\",\"isbn\":\"" + isbn + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    String reserveJson() {
        return "{\"isbn\":\"" + ISBN + "\"}";
    }

    @Test
    void returnHoldsBookForFirstInQueue_notifies_andOnlyHolderGetsIt() throws Exception {
        long loanId = issue("R-00001", ISBN);

        // двое в очереди, повторная бронь того же читателя — 409
        mockMvc.perform(post("/api/me/reservations").with(reader("res-guest", "R-00002"))
                        .contentType(MediaType.APPLICATION_JSON).content(reserveJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.position").value(1));
        mockMvc.perform(post("/api/me/reservations").with(reader("res-teacher", "R-00003"))
                        .contentType(MediaType.APPLICATION_JSON).content(reserveJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(2));
        mockMvc.perform(post("/api/me/reservations").with(reader("res-guest", "R-00002"))
                        .contentType(MediaType.APPLICATION_JSON).content(reserveJson()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("уже есть активная бронь")));

        // возврат: экземпляр закрепляется за первым в очереди на 3 дня, ему уходит уведомление
        mockMvc.perform(post("/api/loans/" + loanId + "/return").with(librarian())).andExpect(status().isOk());
        LocalDate until = LocalDate.now().plusDays(2); // «на 3 дня»: сегодня и ещё два дня включительно
        mockMvc.perform(get("/api/reservations").param("isbn", ISBN).with(librarian()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cardNumber").value("R-00002"))
                .andExpect(jsonPath("$[0].status").value("HELD"))
                .andExpect(jsonPath("$[0].heldUntil").value(until.toString()))
                .andExpect(jsonPath("$[1].cardNumber").value("R-00003"))
                .andExpect(jsonPath("$[1].status").value("WAITING"))
                .andExpect(jsonPath("$[1].position").value(1));
        verify(messaging).convertAndSendToUser(eq("res-guest"), eq(DueSoonNotifier.QUEUE),
                argThat((Object n) -> n instanceof DueSoonNotifier.Notification note
                        && note.isbn().equals(ISBN) && note.dueOn().equals(until)
                        && note.text().contains("закреплена за вами")));
        verify(messaging, never()).convertAndSendToUser(eq("res-teacher"), any(), any(Object.class));
        // фильтр available=true согласован с availableCopies: закреплённый экземпляр — не свободный
        mockMvc.perform(get("/api/books/search").param("available", "true").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.isbn == '" + ISBN + "')]").isEmpty());
        // книгу с активными бронями удалить нельзя
        mockMvc.perform(delete("/api/books/" + ISBN).with(librarian())).andExpect(status().isConflict());

        // свободных экземпляров для остальных нет: книга закреплена
        mockMvc.perform(get("/api/books/" + ISBN)).andExpect(jsonPath("$.availableCopies").value(0));
        mockMvc.perform(post("/api/loans").with(librarian()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"R-00003\",\"isbn\":\"" + ISBN + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("закреплены за читателями")));

        // читателю, за которым закреплена книга, — выдаётся; бронь выполнена
        issue("R-00002", ISBN);
        mockMvc.perform(get("/api/me/reservations").with(reader("res-guest", "R-00002")))
                .andExpect(jsonPath("$[0].status").value("FULFILLED"));
        mockMvc.perform(get("/api/reservations").param("isbn", ISBN).with(librarian()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].cardNumber").value("R-00003"));
    }

    @Test
    void expiredHoldGoesToNextReader_andCancelFreesPlace() throws Exception {
        long loanId = issue("R-00001", ISBN);
        mockMvc.perform(post("/api/me/reservations").with(reader("res-guest", "R-00002"))
                .contentType(MediaType.APPLICATION_JSON).content(reserveJson())).andExpect(status().isCreated());
        String body = mockMvc.perform(post("/api/me/reservations").with(reader("res-teacher", "R-00003"))
                        .contentType(MediaType.APPLICATION_JSON).content(reserveJson()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long teacherReservation = ((Number) JsonPath.read(body, "$.id")).longValue();
        mockMvc.perform(post("/api/loans/" + loanId + "/return").with(librarian())).andExpect(status().isOk());

        // через 4 дня закрепление R-00002 истекло — книга переходит к R-00003
        assertThat(reservationService.expireHolds(LocalDate.now().plusDays(3))).isEqualTo(1);
        mockMvc.perform(get("/api/me/reservations").with(reader("res-guest", "R-00002")))
                .andExpect(jsonPath("$[0].status").value("EXPIRED"));
        mockMvc.perform(get("/api/me/reservations").with(reader("res-teacher", "R-00003")))
                .andExpect(jsonPath("$[0].status").value("HELD"));
        verify(messaging).convertAndSendToUser(eq("res-teacher"), eq(DueSoonNotifier.QUEUE), any(Object.class));

        // чужую бронь отменить нельзя (404); своя закреплённая отменяется, экземпляр освобождается
        mockMvc.perform(delete("/api/me/reservations/" + teacherReservation).with(reader("res-guest", "R-00002")))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/me/reservations/" + teacherReservation).with(reader("res-teacher", "R-00003")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/books/" + ISBN)).andExpect(jsonPath("$.availableCopies").value(1));
    }

    @Test
    void reserveWhileCopiesFree_conflict_andRolesEnforced() throws Exception {
        mockMvc.perform(post("/api/me/reservations").with(reader("res-guest", "R-00002"))
                        .contentType(MediaType.APPLICATION_JSON).content(reserveJson()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.requestId").exists());
        mockMvc.perform(post("/api/me/reservations").with(librarian())
                .contentType(MediaType.APPLICATION_JSON).content(reserveJson())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reservations").with(reader("res-guest", "R-00002"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/me/reservations").with(reader("res-guest", "R-00002"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"isbn\":\"\"}")).andExpect(status().isBadRequest());
    }
}
