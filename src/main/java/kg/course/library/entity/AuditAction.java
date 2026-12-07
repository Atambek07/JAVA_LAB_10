package kg.course.library.entity;

/** ЛР 10, задание 3: действия, попадающие в журнал (список совпадает с CHECK в V10__audit_log.sql). */
public enum AuditAction {
    BOOK_CREATED, BOOK_UPDATED, BOOK_DELETED, LOAN_ISSUED, LOAN_RETURNED, FINE_PAID, USER_CREATED
}
