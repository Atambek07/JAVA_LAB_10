package kg.course.library.repository;

import kg.course.library.entity.AuditAction;
import kg.course.library.entity.AuditEntry;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;

/** ЛР 10, задание 3: журнал действий; фильтры — спецификации (как поиск выдач ЛР 5). */
public interface AuditRepository extends JpaRepository<AuditEntry, Long>, JpaSpecificationExecutor<AuditEntry> {

    /** Фильтр журнала: каждый параметр учитывается, только если задан; {@code to} — не включительно. */
    static Specification<AuditEntry> filter(String username, AuditAction action, Instant from, Instant to) {
        return (root, query, cb) -> cb.and(java.util.stream.Stream.of(
                        username == null || username.isBlank() ? null : cb.equal(root.get("username"), username.trim()),
                        action == null ? null : cb.equal(root.get("action"), action),
                        from == null ? null : cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), from),
                        to == null ? null : cb.lessThan(root.<Instant>get("createdAt"), to))
                .filter(java.util.Objects::nonNull)
                .toArray(jakarta.persistence.criteria.Predicate[]::new));
    }
}
