package kg.course.library.service;

import kg.course.library.entity.AuditAction;
import kg.course.library.entity.AuditEntry;
import kg.course.library.repository.AuditRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/**
 * ЛР 10, задание 3: журнал действий. {@link #record} работает только внутри транзакции действия
 * ({@code Propagation.MANDATORY}): запись и действие фиксируются или откатываются вместе, а вызов
 * без транзакции — ошибка программиста, а не тихая запись «мимо» действия.
 */
@Service
public class AuditService {

    /** Действия без вошедшего пользователя: создание администратора при старте, фоновые задачи. */
    public static final String SYSTEM = "system";

    private final AuditRepository repository;
    private final Clock clock;

    public AuditService(AuditRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Запись от имени текущего пользователя (из SecurityContext) или {@value #SYSTEM}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, String entityType, Object entityId, String description) {
        recordAs(currentUser(), action, entityType, entityId, description);
    }

    /** Запись от имени {@code actor} (самостоятельная регистрация: пользователь ещё не вошёл). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAs(String actor, AuditAction action, String entityType, Object entityId, String description) {
        repository.save(new AuditEntry(Instant.now(clock), actor, action, entityType, String.valueOf(entityId),
                description));
    }

    /** GET /api/admin/audit и страница /admin/audit: фильтры по пользователю, действию, периоду [from; to]. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public Page<AuditEntry> search(String username, AuditAction action, LocalDate from, LocalDate to,
                                   Pageable pageable) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("Начало периода (from) позже конца (to)");
        }
        Instant start = from == null ? null : from.atStartOfDay(clock.getZone()).toInstant();
        Instant end = to == null ? null : to.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        return repository.findAll(AuditRepository.filter(username, action, start, end), pageable);
    }

    static String currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null || auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated()
                ? SYSTEM : auth.getName();
    }
}
