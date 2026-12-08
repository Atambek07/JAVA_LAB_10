# ЛР 10 — ответы на контрольные вопросы

Все примеры — из этого проекта (`src/main/java/kg/course/library/...`).

## Содержание
1. [Слои приложения](#1-слои-приложения-и-ответственность-каждого-слоя)
2. [Путь запроса POST /api/loans](#2-как-проходит-запрос-post-apiloans)
3. [Ограничения целостности: БД и сервис](#3-ограничения-целостности-бд-и-сервисный-слой)
4. [BigDecimal вместо double](#4-почему-для-денег-bigdecimal-а-не-double)
5. [Последний экземпляр при одновременных запросах](#5-выдача-последнего-экземпляра-при-одновременных-запросах)
6. [Журнал в транзакции, WebSocket после фиксации](#6-журнал-в-той-же-транзакции-websocket--после-фиксации)
7. [Защита от уязвимостей](#7-меры-защиты-от-уязвимостей)
8. [Виды тестов](#8-виды-тестов)
9. [Конфигурация окружений и секреты](#9-конфигурация-для-разных-окружений-и-секреты)
10. [Проверка работоспособности после развёртывания](#10-как-понять-что-система-работает-после-развёртывания)

---

## 1. Слои приложения и ответственность каждого слоя

| Пакет | Слой | Отвечает за | Примеры |
|---|---|---|---|
| `entity` | модель предметной области | JPA-сущности, перечисления, инварианты одного объекта | `Book`, `Loan`, `Reader`, `Fine` (`Fine.pay` не даёт оплатить дважды), `Reservation`, `AuditEntry`, `ReaderCategory` (срок, лимит, ставка штрафа) |
| `repository` | доступ к данным | запросы к PostgreSQL: Spring Data JPA, спецификации, `JdbcClient` для отчётов | `LoanRepository`, `BookRepository.findByIsbnForUpdate` (блокировка строки), `ReportRepository.finesByMonth` (SQL с `GROUP BY`), `AuditRepository.filter` |
| `service` | бизнес-логика | правила выдачи, транзакции, права методов (`@PreAuthorize`), события, фоновые задачи | `LibraryService` (6 правил выдачи), `ReservationService`, `FineService`, `AuditService`, `AuthService`, `ReservationExpiryJob` |
| `web` | представление | REST-контроллеры, DTO и их валидация, страницы Thymeleaf, ProblemDetail | `LoanController`, `FineController`, `AdminController`, `LoansPageController`, `AuditPageController`, `ApiExceptionHandler` |
| `config` | инфраструктура | безопасность (две цепочки фильтров), JWT, WebSocket, `AppProperties`, `Clock`, пулы потоков, OpenAPI | `SecurityConfig`, `WebSocketConfig`, `AppProperties`, `LibraryConfig` |

Правило ЛР 10 (задание 4): контроллеры работают только с сервисами. Проверка: `grep -rn "import kg.course.library.repository" src/main/java/kg/course/library/web` находит одну строку — `ReportController` импортирует record `BookStat`. Это DTO-проекция строки отчёта (тип возвращаемого значения `ReportService.topBooks`), а не репозиторий: ни один контроллер не вызывает методы `*Repository`, для отчётов есть `ReportService`.

## 2. Как проходит запрос POST /api/loans

1. **Фильтры.** `RequestIdFilter` (ЛР 9) берёт `X-Request-Id` или создаёт UUID, кладёт в MDC и в заголовок ответа. Затем API-цепочка `SecurityFilterChain` (`securityMatcher("/api/**")`, ЛР 6): `BearerTokenAuthenticationFilter` проверяет подпись JWT (HMAC SHA-256, `JWT_SECRET`) и срок, `JwtAuthenticationConverter` превращает claim `roles` в `ROLE_*`. Правило `/api/loans/** → LIBRARIAN, ADMIN`: без токена — 401, читатель — 403 (ProblemDetail из `AuthenticationEntryPoint`/`AccessDeniedHandler`).
2. **Контроллер.** `LoanController.issue(@Valid @RequestBody IssueRequest)` — Jackson читает JSON, Bean Validation проверяет `@NotBlank` номера билета и ISBN; ошибка → `MethodArgumentNotValidException` → 400 с `errors`.
3. **Сервис.** `LibraryService.issueBook` — прокси Spring: сначала `@PreAuthorize(STAFF)` (вторая линия защиты), затем `@Transactional` открывает транзакцию.
4. **Транзакция и БД.** Читатель (`findById`), книга под `SELECT … FOR UPDATE` (`findByIsbnForUpdate`), шесть правил: читатель есть (404), книга есть (404), нет просрочек (409), **нет неоплаченных штрафов (409, ЛР 10)**, лимит категории (409), есть свободный экземпляр без закреплений за чужими бронями (409). Затем `INSERT INTO loans`, метрика `library.loans.issued`, выполнение своей брони, запись `LOAN_ISSUED` в `audit_log` (та же транзакция), публикация `LoanEvent`.
5. **Фиксация.** `COMMIT`; после него `LoanEventNotifier` (`AFTER_COMMIT`) шлёт событие в `/topic/loans`.
6. **Ответ.** 201 Created, `Location: /api/loans/{id}`, тело `LoanResponse`.
7. **Ошибки.** Любое исключение ловит `ApiExceptionHandler` → `application/problem+json` с `type`, `title`, `status`, `detail`, `instance`, `requestId`; транзакция откатывается (откат удаляет и запись журнала).

## 3. Ограничения целостности: БД и сервисный слой

**База данных** (миграции `V1…V10`): первичные и уникальные ключи (`users.username`, `fines.loan_id`), внешние ключи (`loans → books, readers`, `fines → readers`, `reservations → books, readers`), `NOT NULL`, `CHECK` (`due_on >= issued_on`, `amount > 0`, `days_overdue > 0`, `paid_on >= accrued_on`, допустимые значения `audit_log.action`).

**Сервисный слой:** правила, которые зависят от нескольких строк или от времени — лимит книг категории, просрочки, неоплаченные штрафы, свободные экземпляры с учётом закреплений, одна активная бронь на книгу и не более трёх всего, срок закрепления 3 дня.

**Почему дублируется.** Сервис даёт понятное сообщение и правильный код (409 с текстом), а БД — последний рубеж: от гонок двух транзакций (`DataIntegrityViolationException` → 409 в `ApiExceptionHandler`), от ошибок в коде и от записи данных мимо приложения (SQL-консоль, миграции).

Не каждое правило можно выразить ограничением БД. Для них защиту от гонок дают блокировки:
- лимит «не более 3 активных броней» — блокировка строки читателя (`ReaderRepository.findForUpdate`, `SELECT … FOR UPDATE`) в `ReservationService.reserve`;
- повторный возврат выдачи, повторная оплата штрафа, отмена брони одновременно с выдачей по ней — оптимистическая блокировка `@Version` у `Loan`, `Fine`, `Reservation` (миграция V11): второе изменение получает 409, а не перезаписывает первое (тест `LastCopyRaceTest.twoConcurrentReturnsOfSameLoan_oneFineOneAuditEntry`).

## 4. Почему для денег BigDecimal, а не double

`double` — двоичная дробь: `0.1` в нём хранится приближённо, `0.1 + 0.2 = 0.30000000000000004`, и суммы штрафов накапливали бы ошибку в копейках. `BigDecimal` хранит десятичное число точно и задаёт явное округление. В проекте: ставка `ReaderCategory.finePerDay` создаётся из строки (`new BigDecimal("5.00")`), `fineFor(days)` = ставка × дни с `setScale(2, HALF_UP)`; в БД `fines.amount NUMERIC(10,2)`; отчёт `ReportRepository.finesByMonth` читает `rs.getBigDecimal`. Сравнение в тестах — `isEqualByComparingTo` (у `BigDecimal.equals` учитывается масштаб: `5.0 ≠ 5.00`).

## 5. Выдача последнего экземпляра при одновременных запросах

Без блокировки две транзакции одновременно видят «на руках 0 из 1» и обе вставляют выдачу. Решение (ЛР 7, задание 3): `BookRepository.findByIsbnForUpdate` с `@Lock(LockModeType.PESSIMISTIC_WRITE)` → `SELECT … FOR UPDATE`. Вторая транзакция ждёт на строке книги, пока первая не зафиксирует выдачу, затем видит «на руках 1 из 1» → 409. Тот же замок берёт возврат (`returnBook`), чтобы закрепление брони не смешивалось с параллельной выдачей. Проверяет `LastCopyRaceTest` (две параллельные выдачи на PostgreSQL в Testcontainers → ровно одна). `Book.@Version` (ЛР 5) дополнительно защищает редактирование книги от потерянного обновления.

## 6. Журнал в той же транзакции, WebSocket — после фиксации

**Журнал** — часть данных: запись «выдана книга» без выдачи (или выдача без записи) — ложь в аудите. Поэтому `AuditService.record` помечен `@Transactional(propagation = MANDATORY)`: пишет в транзакции действия и падает, если её нет. Откат действия откатывает запись. Тест: `AuditIntegrationTest` — пакетная выдача, вторая книга даёт 409, число `LOAN_ISSUED` не меняется.

**WebSocket** — внешний побочный эффект, его нельзя откатить. Если отправить уведомление до `COMMIT`, а транзакция откатится, клиенты увидят несуществующую выдачу; кроме того, клиент, получив сообщение, сразу перечитывает таблицу и до фиксации увидел бы старые данные. Поэтому `LoanEventNotifier` и `ReservationNotifier` — `@TransactionalEventListener(phase = AFTER_COMMIT)`: событие публикуется внутри транзакции, а отправка происходит только после успешной фиксации.

## 7. Меры защиты от уязвимостей

| Угроза | Защита | Где |
|---|---|---|
| SQL-инъекция | только параметры (`:year`, `?`) и JPA Criteria; склейки строк в SQL нет | `ReportRepository` (`JdbcClient.param`), `AuditRepository.filter`; уязвимый вариант и тест — ЛР 4 |
| Обход каталогов | `resolve(name).normalize()` + `startsWith(reportsDir)` → 400 | `OverdueReportService.resolveFile` (проверены `../application.properties`, `..%2F..%2Fpom.xml`) |
| Подмена файлов | тип обложки по первым байтам (PNG/JPEG), размер ≤ 2 МБ → 415/413 | `CoverService` |
| CSRF | веб-цепочка с сессией — CSRF включён, токен в `<meta>` и `hx-headers`; API без cookie, только Bearer — CSRF выключен | `SecurityConfig`, `fragments/layout.html` |
| Пароли | BCrypt (соль, стоимость 10); у токенов обновления в БД только SHA-256 | `SecurityConfig.passwordEncoder`, `AuthService` |
| Перебор учётных записей | одинаковый ответ 401 на неверное имя и неверный пароль | `ApiExceptionHandler` |
| Раскрытие сведений об ошибках | 500 — общий текст без стека и SQL, подробности только в логе по `requestId`; Swagger и api-docs выключены в prod | `ApiExceptionHandler`, `application-prod.properties` |
| Секреты | только из переменных окружения, `.env` не в git, слабый `JWT_SECRET` не стартует | `AppProperties` (`@Validated`) |
| Права | URL-правила + `@PreAuthorize` на методах сервисов; читатель видит только свои выдачи (`LoanSecurity`) | `SecurityConfig`, `LibraryService`, `FineService`, `AuditService` |
| Журналы | пароли, токены и `Authorization` не логируются; `X-Request-Id` очищается от переводов строк | `RequestIdFilter` |

## 8. Виды тестов

| Вид | Инструменты | Что проверяет | Примеры |
|---|---|---|---|
| Модульные | JUnit 5, Mockito, AssertJ | бизнес-правила без БД и Spring | `LibraryServiceTest` (6 правил выдачи), `FineServiceTest` (ставки, оплата), `ReservationServiceTest`, `EntitiesValidationTest` |
| Срез веб-слоя | `@WebMvcTest`, MockMvc | контроллер, валидация, ProblemDetail, коды | `BookControllerTest`, `BookDetailsControllerTest` |
| Интеграционные | `@SpringBootTest`, Testcontainers PostgreSQL 17, MockMvc | весь путь до реальной БД: миграции, транзакции, безопасность | `FineIntegrationTest`, `AuditIntegrationTest`, `ReservationIntegrationTest`, `SecurityMatrixTest` (матрица «роль — эндпоинт — код»), `WebPagesIntegrationTest` |
| Репозиторий | `@DataJpaTest` + Testcontainers | миграции V1–V10, запросы | `RepositoryTest` |
| Конкурентность | `ExecutorService`, `CountDownLatch` | гонки | `ViewCounterRaceTest`, `LastCopyRaceTest` |
| Внешний сервис | `MockRestServiceServer` | Open Library: 404, 5xx, тайм-аут, повтор, кэш | `OpenLibraryClientTest`, `OpenLibraryRetryTest`, `OpenLibraryCacheTest` |
| WebSocket | STOMP-клиент | события выдачи, личная очередь | `WebSocketIntegrationTest` |
| Эксплуатация | MockMvc | Actuator, `X-Request-Id`, профили | `OperationsIntegrationTest`, `ProfilesIntegrationTest` |

Покрытие — JaCoCo: `./mvnw verify` падает, если покрыто меньше 70 % строк.

## 9. Конфигурация для разных окружений и секреты

- `application.properties` — общие параметры, значения из `${VAR:умолчание}`.
- Профили: `application-dev.properties` (show-sql, DEBUG для `kg.course.library`, Swagger) и `application-prod.properties` (INFO, JSON-логи ECS, Swagger выключен). Выбор — `SPRING_PROFILES_ACTIVE`; в контейнере `prod`.
- `AppProperties` — record с `@ConfigurationProperties(prefix = "app")` и `@Validated`: JWT, хранилище, Open Library, расписания, брони (`app.reservations.hold-days`). Без обязательной переменной приложение не стартует и называет параметр.
- Секреты (`DB_PASSWORD`, `JWT_SECRET`, `ADMIN_PASSWORD`, `GRAFANA_ADMIN_PASSWORD`) — только переменные окружения. Для Docker — файл `.env` (права 600, в `.gitignore`), шаблон без значений — `.env.example`.

## 10. Как понять, что система работает после развёртывания

- `docker compose ps` — у `db` и `app` статус `healthy` (healthcheck `pg_isready` и `/actuator/health/readiness`).
- `GET /actuator/health/liveness` и `/readiness` — UP; `/actuator/health` для ADMIN показывает детали, включая `openLibrary` (UP/DOWN и время ответа).
- `GET /actuator/info` — версия и время сборки.
- `GET /actuator/metrics/library.loans.issued`, `library.loans.rejected` (тег `reason`, в том числе `unpaid_fines`), `library.loans.active`, `library.openlibrary.requests`; Prometheus и дашборд Grafana (RPS, p95, доля 5xx).
- Логи: одна строка на запрос с `requestId`; тот же `requestId` в ProblemDetail ошибки.
- Журнал действий `/admin/audit` — кто и что сделал.
- Дымовой прогон сценария демонстрации из `LAB10_COMPLETE_GUIDE.md`.
