package kg.course.library.service;

import kg.course.library.entity.AuditAction;
import kg.course.library.entity.Fine;
import kg.course.library.entity.Loan;
import kg.course.library.repository.FineRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * ЛР 10, задание 2: начисление и оплата штрафов за просрочку.
 * Ставка за день — {@code ReaderCategory.finePerDay()}, сумма — {@code BigDecimal}.
 */
@Service
public class FineService {

    private static final Logger log = LoggerFactory.getLogger(FineService.class);
    private static final String STAFF = "hasAnyRole('LIBRARIAN', 'ADMIN')";

    private final FineRepository fines;
    private final AuditService audit;

    public FineService(FineRepository fines, AuditService audit) {
        this.fines = fines;
        this.audit = audit;
    }

    /** Возврат позже срока — штраф в той же транзакции, что и возврат; в срок — ничего. */
    @Transactional
    public Optional<Fine> accrueIfLate(Loan loan, LocalDate returnedOn) {
        if (!returnedOn.isAfter(loan.getDueOn())) {
            return Optional.empty();
        }
        Fine fine = fines.save(Fine.forLateReturn(loan, returnedOn));
        log.info("Штраф №{}: {} сом, читатель {}, просрочка {} дн.", fine.getId(), fine.getAmount(),
                fine.getReader().getCardNumber(), fine.getDaysOverdue());
        return Optional.of(fine);
    }

    @Transactional(readOnly = true)
    public boolean hasUnpaid(String cardNumber) {
        return fines.existsByReaderCardNumberAndPaidOnIsNull(cardNumber);
    }

    /** POST /api/fines/{id}/pay: библиотекарь отмечает оплату. Нет штрафа — 404, уже оплачен — 409. */
    @PreAuthorize(STAFF)
    @Transactional
    public Fine pay(long id, LocalDate date) {
        Fine fine = fines.findWithReaderById(id).orElseThrow(() ->
                new NotFoundException("Штраф №" + id + " не найден"));
        fine.pay(date);
        Fine saved = fines.save(fine);
        audit.record(AuditAction.FINE_PAID, "FINE", id, "Оплачен штраф " + fine.getAmount() + " сом, читатель "
                + fine.getReader().getCardNumber() + ", книга «" + fine.getBookTitle() + "»");
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Fine> finesOf(String cardNumber) {
        return fines.findByReaderCardNumberOrderByAccruedOnDescIdDesc(cardNumber);
    }

    /** Список для библиотекаря: все или только неоплаченные, при желании — одного читателя. */
    @PreAuthorize(STAFF)
    @Transactional(readOnly = true)
    public List<Fine> search(String cardNumber, boolean unpaidOnly) {
        List<Fine> list = cardNumber != null && !cardNumber.isBlank()
                ? fines.findByReaderCardNumberOrderByAccruedOnDescIdDesc(cardNumber.trim())
                : unpaidOnly ? fines.findByPaidOnIsNullOrderByAccruedOnAscIdAsc() : fines.findAllByOrderByAccruedOnDescIdDesc();
        return unpaidOnly ? list.stream().filter(f -> !f.isPaid()).toList() : list;
    }
}
