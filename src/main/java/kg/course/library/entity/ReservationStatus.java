package kg.course.library.entity;

import java.util.List;

/** ЛР 10, задание 1: состояние брони. */
public enum ReservationStatus {
    /** В очереди, экземпляра пока нет. */
    WAITING,
    /** Экземпляр закреплён за читателем до {@code heldUntil}; выдать его другому нельзя. */
    HELD,
    /** Книга выдана читателю. */
    FULFILLED,
    /** Отменена читателем. */
    CANCELLED,
    /** Закрепление истекло, книга передана следующему в очереди. */
    EXPIRED;

    /** Активные брони: занимают место в очереди и в лимите читателя. */
    public static final List<ReservationStatus> ACTIVE = List.of(WAITING, HELD);

    public boolean isActive() {
        return this == WAITING || this == HELD;
    }
}
