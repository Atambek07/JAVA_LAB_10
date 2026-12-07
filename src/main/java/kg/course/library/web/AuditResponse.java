package kg.course.library.web;

import kg.course.library.entity.AuditAction;
import kg.course.library.entity.AuditEntry;

import java.time.Instant;

/** ЛР 10, задание 3: запись журнала в ответе API. */
public record AuditResponse(long id, Instant createdAt, String username, AuditAction action, String entityType,
                            String entityId, String description) {
    public static AuditResponse from(AuditEntry e) {
        return new AuditResponse(e.getId(), e.getCreatedAt(), e.getUsername(), e.getAction(), e.getEntityType(),
                e.getEntityId(), e.getDescription());
    }
}
