package kg.course.library.web;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * ЛР 9, задание 7: идентификатор запроса и журнал запросов.
 * <ul>
 *   <li>идентификатор — заголовок {@code X-Request-Id} клиента (если он безопасен) или новый UUID;</li>
 *   <li>он кладётся в MDC под ключом {@code requestId} (попадает во все строки журнала этого запроса
 *       и в ProblemDetail — {@link ApiExceptionHandler}) и возвращается в заголовке ответа;</li>
 *   <li>по завершении — одна строка журнала: метод, путь, код, длительность, requestId, пользователь.</li>
 * </ul>
 * Фильтр стоит первым ({@code HIGHEST_PRECEDENCE}), раньше Spring Security, поэтому и отказы 401/403
 * получают идентификатор. В журнал не пишутся строка запроса, тело и заголовки (в том числе
 * {@code Authorization}): там могут быть пароли и токены.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";
    /** Имя пользователя, которое запоминает {@link #rememberUser()} внутри цепочки безопасности. */
    static final String USER_ATTRIBUTE = RequestIdFilter.class.getName() + ".user";

    /** Чужой идентификатор принимается, только если он короткий и без управляющих символов (защита журнала от подделки строк). */
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._:-]{1,64}");

    private static final Logger accessLog = LoggerFactory.getLogger("kg.course.library.access");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = request.getHeader(HEADER);
        if (requestId == null || !SAFE_ID.matcher(requestId).matches()) {
            requestId = UUID.randomUUID().toString();
        }
        long start = System.nanoTime();
        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER, requestId);
        boolean failed = false;
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException e) {
            failed = true;
            throw e;
        } finally {
            long durationMs = (System.nanoTime() - start) / 1_000_000;
            // исключение, дошедшее до контейнера, станет ответом 500
            int status = failed ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
            Object user = request.getAttribute(USER_ATTRIBUTE);
            String path = request.getRequestURI();
            accessLog.atInfo()
                    .addKeyValue("http.method", request.getMethod())
                    .addKeyValue("url.path", path)
                    .addKeyValue("http.status", status)
                    .addKeyValue("duration.ms", durationMs)
                    .addKeyValue("user.name", user != null ? user : "-")
                    .log("{} {} {} {} ms requestId={} user={}", request.getMethod(), path, status, durationMs,
                            requestId, user != null ? user : "-");
            MDC.remove(MDC_KEY);
        }
    }

    /**
     * Фильтр для обеих цепочек Spring Security: после аутентификации запоминает имя пользователя
     * в атрибуте запроса. Сам {@code RequestIdFilter} работает снаружи цепочки, где контекст
     * безопасности к концу запроса уже очищен.
     */
    public static Filter rememberUser() {
        return (request, response, chain) -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
                request.setAttribute(USER_ATTRIBUTE, auth.getName());
            }
            chain.doFilter(request, response);
        };
    }
}
