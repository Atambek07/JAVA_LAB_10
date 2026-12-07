package kg.course.library.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/** ЛР 10, задание 1: ежедневное снятие истёкших закреплений (cron {@code app.reservations.expiry-cron}). */
@Component
public class ReservationExpiryJob {

    private final ReservationService reservations;
    private final Clock clock;

    public ReservationExpiryJob(ReservationService reservations, Clock clock) {
        this.reservations = reservations;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.reservations.expiry-cron}")
    public int run() {
        return reservations.expireHolds(LocalDate.now(clock));
    }
}
