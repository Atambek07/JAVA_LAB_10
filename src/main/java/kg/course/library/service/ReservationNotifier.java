package kg.course.library.service;

import kg.course.library.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * ЛР 10, задание 1: уведомление о закреплении книги в личную очередь WebSocket читателя
 * ({@code /user/queue/notifications}, тот же формат, что у напоминаний ЛР 8). Отправка — только
 * после фиксации: при откате возврата читатель не получит ложное «книга ждёт вас».
 */
@Component
public class ReservationNotifier {

    private static final Logger log = LoggerFactory.getLogger(ReservationNotifier.class);

    private final UserRepository users;
    private final SimpMessagingTemplate messaging;

    public ReservationNotifier(UserRepository users, SimpMessagingTemplate messaging) {
        this.users = users;
        this.messaging = messaging;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onHeld(ReservationHeldEvent event) {
        var user = users.findByReaderCardNumber(event.cardNumber());
        if (user.isEmpty()) {
            // читатель без учётной записи (заведён библиотекарем) — увидит закрепление у библиотекаря
            log.info("Закрепление брони №{}: у читателя {} нет учётной записи", event.reservationId(), event.cardNumber());
            return;
        }
        String text = "Книга «" + event.title() + "» закреплена за вами до " + event.heldUntil()
                + " включительно — заберите её в библиотеке";
        messaging.convertAndSendToUser(user.get().getUsername(), DueSoonNotifier.QUEUE,
                new DueSoonNotifier.Notification(text, event.isbn(), event.heldUntil()));
    }
}
