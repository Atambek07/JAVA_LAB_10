package kg.course.library.service;

import kg.course.library.repository.LoanRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Задание 5: проверка принадлежности выдачи для выражения
 * {@code @PreAuthorize("... or @loanSecurity.isOwner(#id, authentication)")}.
 * Номер билета берётся из утверждения {@code cardNumber} токена.
 */
@Component("loanSecurity")
public class LoanSecurity {

    private final LoanRepository loanRepository;

    public LoanSecurity(LoanRepository loanRepository) {
        this.loanRepository = loanRepository;
    }

    @Transactional(readOnly = true)
    public boolean isOwner(long loanId, Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }
        String cardNumber = jwt.getClaimAsString("cardNumber");
        return cardNumber != null && loanRepository.existsByIdAndReaderCardNumber(loanId, cardNumber);
    }
}
