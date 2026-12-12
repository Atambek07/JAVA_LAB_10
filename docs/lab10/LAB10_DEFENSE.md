# ЛР 10 с нуля: итоговая система «Библиотека» — теория, как сделано и как объяснить

ЛР 10 — итоговая: на защите показывают и объясняют **всю систему**, а не только новые функции. Поэтому файл состоит из двух частей:

- **Часть I** — вся система за ЛР 1–9: по каждой лабе теория, где это в коде и что спросят.
- **Часть II** — новое в ЛР 10: бронирование, штрафы, журнал действий, качество, README и демонстрация. По каждому заданию сначала **теория**, потом **как сделано** (файлы, код, SQL, что происходит по шагам), потом **как проверить**.

В конце — план защиты, вопросы преподавателя с ответами и словарь.

Подробные разборы: веб и HTMX — [HTMX_GUIDE.md](HTMX_GUIDE.md); полный код, все ответы API и пошаговый сценарий — [LAB10_COMPLETE_GUIDE.md](LAB10_COMPLETE_GUIDE.md) и [API_EXAMPLES.md](API_EXAMPLES.md); контрольные вопросы — [LAB10_ANSWERS.md](LAB10_ANSWERS.md). Подробные гайды прошлых лаб лежат в их репозиториях: `docs/lab8/LAB8_DEFENSE.md` в `JAVA_LAB_8`, `docs/lab9/LAB9_DEFENSE.md` в `JAVA_LAB_9`.

Все пути указаны относительно папки `library/`. Java-классы лежат в `src/main/java/kg/course/library/`.

## Содержание

**Начало**
1. [Главная мысль за 1 минуту](#1-главная-мысль-за-1-минуту)
2. [Архитектура: слои и путь запроса](#2-архитектура-слои-и-путь-запроса)

**Часть I. Вся система за ЛР 1–9**
3. [ЛР 1–2. Предметная область и правила выдачи](#3-лр-12-предметная-область-и-правила-выдачи)
4. [ЛР 3. REST API, DTO, валидация, ProblemDetail](#4-лр-3-rest-api-dto-валидация-problemdetail)
5. [ЛР 4. PostgreSQL, Flyway, JPA, транзакции](#5-лр-4-postgresql-flyway-jpa-транзакции)
6. [ЛР 5. Пагинация, Specifications, @Version, тесты](#6-лр-5-пагинация-specifications-version-тесты)
7. [ЛР 6. Spring Security и JWT](#7-лр-6-spring-security-и-jwt)
8. [ЛР 7. Внешний сервис, многопоточность, файлы, фон](#8-лр-7-внешний-сервис-многопоточность-файлы-фон)
9. [ЛР 8. Веб-интерфейс, HTMX, WebSocket](#9-лр-8-веб-интерфейс-htmx-websocket)
10. [ЛР 9. Docker и эксплуатация](#10-лр-9-docker-и-эксплуатация)

**Часть II. Новое в ЛР 10**
11. [Схема БД после ЛР 10](#11-схема-бд-после-лр-10)
12. [Задание 1. Бронирование](#12-задание-1-бронирование)
13. [Задание 2. Штрафы](#13-задание-2-штрафы)
14. [Задание 3. Журнал действий](#14-задание-3-журнал-действий)
15. [Задание 4. Качество](#15-задание-4-качество)
16. [Задания 5–6. README и демонстрация](#16-задания-56-readme-и-демонстрация)
17. [Параллельные запросы: какие блокировки где](#17-параллельные-запросы-какие-блокировки-где)
18. [Тесты](#18-тесты)

**Защита**
19. [План защиты на 10–15 минут](#19-план-защиты-на-1015-минут)
20. [Вопросы преподавателя и ответы](#20-вопросы-преподавателя-и-ответы)
21. [Словарь терминов](#21-словарь-терминов)

---

## 1. Главная мысль за 1 минуту

Скажи преподавателю так:

> «Это итоговая система „Библиотека“ на Java 21, Spring Boot 4 и PostgreSQL 17. Она поднимается с пустой БД одной командой `docker compose up --build`.
> Есть REST API с JWT и веб-интерфейс на Thymeleaf + HTMX, три роли: читатель, библиотекарь, администратор.
> В ЛР 10 я добавил три функции через все слои — миграция, сущность, сервис, REST API, страница, тесты.
> Первая — бронирование с очередью: при возврате книга закрепляется за первым в очереди на 3 дня, и он сразу получает уведомление через WebSocket; ночная задача снимает истёкшие закрепления и передаёт книгу следующему.
> Вторая — штрафы за просрочку: деньги в `BigDecimal` и `numeric(10,2)`, ставка в `ReaderCategory`, при неоплаченном штрафе выдача запрещена, есть отчёт по месяцам на SQL с группировкой.
> Третья — журнал действий: запись идёт в той же транзакции, что и действие, поэтому откат действия убирает и запись.
> Тестов 385, покрытие строк 91 % при пороге 70 %, сборка без предупреждений компилятора».

---

## 2. Архитектура: слои и путь запроса

### 2.1. Теория: зачем слои

Код делят на **слои**, у каждого одна обязанность, и вызывать можно только «вниз»:

```
web/         принять HTTP-запрос, проверить формат, вызвать сервис, вернуть ответ (JSON или HTML)
   ↓
service/     бизнес-правила и транзакции: «можно ли выдать книгу», «начислить штраф»
   ↓
repository/  доступ к БД: Spring Data JPA и SQL-отчёты
   ↓
entity/      классы-таблицы (JPA-сущности) и enum
config/      настройка Spring: безопасность, WebSocket, пулы потоков, AppProperties
```

Зачем: правило выдачи описано **один раз** в сервисе, и его используют и REST API, и веб-страницы. Поменяли БД — меняется только `repository/`. Каждый слой тестируется отдельно.

**Требование ЛР 10:** пакеты строго `entity`, `repository`, `service`, `web`, `config`, и **контроллеры не ходят в репозитории напрямую** — только через сервисы. В корне пакета остался только `LibraryApplication`.

### 2.2. Путь одного запроса через всю систему

Библиотекарь возвращает книгу: `POST /api/loans/{id}/return`.

```
1. RequestIdFilter              requestId → MDC и заголовок ответа                        (ЛР 9)
2. API-цепочка Spring Security  проверка подписи и срока JWT, роль LIBRARIAN             (ЛР 6)
3. LoanController               разбор запроса                                            (ЛР 3)
4. LibraryService.returnBook    @PreAuthorize(STAFF) + @Transactional — ОДНА транзакция:  (ЛР 4, 6)
     ├─ lockBook(isbn)                      SELECT … FOR UPDATE — строка книги заблокирована (ЛР 7)
     ├─ loan.markReturned(date)             выдача закрыта; @Version ловит двойной возврат (409)
     ├─ fines.accrueIfLate(...)             просрочка → штраф                       ← ЛР 10, задание 2
     ├─ audit.record(LOAN_RETURNED)         запись в журнал                         ← ЛР 10, задание 3
     ├─ reservations.assignFreeCopies(book) экземпляр → первому в очереди броней    ← ЛР 10, задание 1
     └─ publishEvent(LoanEvent), publishEvent(ReservationHeldEvent)
5. COMMIT
6. После COMMIT (@TransactionalEventListener(AFTER_COMMIT)):                          (ЛР 8)
     ├─ /topic/loans               обновить таблицы выдач у всех библиотекарей
     └─ /user/queue/notifications  личное сообщение читателю «книга закреплена за вами»
7. Ответ 200 JSON; при ошибке — ProblemDetail с requestId                              (ЛР 3, 9)
```

Если на шаге 4 случится любая ошибка, откатится **всё сразу**: возврат, штраф, запись журнала и закрепление. Уведомления тоже не уйдут — они отправляются только после COMMIT.

---

# Часть I. Вся система за ЛР 1–9

## 3. ЛР 1–2. Предметная область и правила выдачи

**Что это.** Доменная модель: книга (`Book`, ключ — `Isbn`), автор (`Author`), читатель (`Reader`, номер билета `R-00001`), выдача (`Loan`). Категории читателей — enum `entity/ReaderCategory`:

| Категория | Срок выдачи, дней | Максимум книг на руках | Штраф за день (ЛР 10), сом |
|---|--:|--:|--:|
| `STUDENT` | 14 | 3 | 5.00 |
| `TEACHER` | 30 | 10 | 3.00 |
| `GUEST` | 7 | 1 | 10.00 |

**Правила выдачи** (в ЛР 10 их шесть) — `LibraryService.issueValidated`:
1. читатель существует;
2. книга существует;
3. у читателя нет просроченных выдач → `OverdueException`;
4. **(ЛР 10)** нет неоплаченных штрафов → `UnpaidFinesException`;
5. не превышен лимит категории → `LimitExceededException`;
6. есть свободный экземпляр (с учётом закреплённых за другими) → `BookUnavailableException`.

Срок возврата считает сама категория: `category.dueDate(issuedOn)`. **Ещё из ЛР 2:** импорт книг из CSV (`service/BookCsvImporter`) и отчёты.

**Что спросят:** «Где правила выдачи?» — в одном методе сервиса `issueValidated`, он используется и для одиночной, и для пакетной выдачи.

## 4. ЛР 3. REST API, DTO, валидация, ProblemDetail

**REST** — стиль API: ресурсы адресуются путями (`/api/books/{isbn}`), действия — HTTP-методами (`GET` читать, `POST` создать, `PUT` изменить, `DELETE` удалить), результат — кодом ответа (`200`, `201`, `204`, `400`, `404`, `409`).

**DTO** (Data Transfer Object) — отдельные record'ы для входа и выхода API (`CreateBookRequest`, `BookResponse`), а не сущности. Зачем: API не зависит от структуры таблиц, наружу не утекают лишние поля, нет бесконечной рекурсии JSON на связях.

**Валидация** — аннотации `@NotBlank`, `@Min`, `@Size` на полях DTO и `@Valid` на параметре контроллера. Неверные данные → `400` с перечнем ошибок по полям.

**ProblemDetail** (RFC 9457) — стандартный формат ошибки, `Content-Type: application/problem+json`:

```json
{"type":"about:blank","title":"Conflict","status":409,
 "detail":"У читателя R-00001 есть неоплаченные штрафы — выдача невозможна до оплаты",
 "instance":"/api/loans","requestId":"3f2a9c1e-..."}
```

Все исключения переводит в коды один класс `web/ApiExceptionHandler` (`@RestControllerAdvice`):

| Исключение | Код |
|---|---|
| ошибки валидации, `IllegalArgumentException`, неверная сортировка | 400 |
| нет или неверный токен (`AuthenticationException`) | 401 |
| нет прав (`AccessDeniedException`) | 403 |
| `NotFoundException` | 404 |
| `LibraryException` и наследники (лимит, просрочка, нет экземпляров, **бронь, неоплаченные штрафы**), `IllegalStateException`, конфликт `@Version`, нарушение ограничения БД | 409 |
| файл больше 2 МБ | 413 |
| не PNG и не JPEG | 415 |
| Open Library ответил 5xx | 502 |
| Open Library не ответил вовремя | 504 |
| всё остальное | 500 (без деталей наружу) |

**Swagger** (springdoc-openapi) — документация API по адресу `/swagger-ui.html`, генерируется из контроллеров и аннотаций `@Operation`.

## 5. ЛР 4. PostgreSQL, Flyway, JPA, транзакции

**Flyway** — миграции БД. Схема описывается SQL-файлами `db/migration/V<номер>__<описание>.sql`. При старте Flyway смотрит таблицу `flyway_schema_history` и применяет только новые файлы по порядку. **Применённые миграции не редактируют**, только добавляют новую с номером +1. Поэтому схема на любой машине одинаковая.

**JPA / Hibernate** — объектно-реляционное отображение: класс с `@Entity` — таблица, поле — столбец, связи `@ManyToOne` и т. п. **Spring Data JPA** создаёт реализацию репозитория по имени метода: `countByReaderCardNumberAndReturnedOnIsNull(card)` → `SELECT count(*) FROM loans WHERE card_number=? AND returned_on IS NULL`.

**`JdbcClient`** — чистый SQL для отчётов, где JPA неудобна (группировки, агрегаты): `repository/ReportRepository`. Параметры именованные (`:year`), поэтому SQL-инъекция невозможна.

**Транзакция** — группа операций «всё или ничего» (ACID). `@Transactional` на методе сервиса: Spring открывает транзакцию перед методом, коммитит после, откатывает при `RuntimeException`. `@Transactional(readOnly = true)` — для чтения.

**Что спросят:** «Что будет, если в середине пакетной выдачи одна книга не прошла?» — исключение откатит всю транзакцию, ни одна выдача не сохранится.

## 6. ЛР 5. Пагинация, Specifications, @Version, тесты

**Пагинация** — отдавать данные страницами: `GET /api/books?page=0&size=10&sort=title`. `Pageable` → SQL `LIMIT 10 OFFSET 0` + `SELECT count(*)`.

**Specifications** — построение условия `WHERE` из частей во время выполнения: фильтр по названию, автору, году, доступности добавляется, только если параметр задан (`repository/BookSpecifications`). В ЛР 10 так же устроены фильтры журнала (`AuditRepository.filter`).

**`@Version` (оптимистическая блокировка)** — столбец `version` в строке. При изменении Hibernate пишет `UPDATE ... SET version = version + 1 WHERE id = ? AND version = <прочитанная>`. Если кто-то успел изменить строку раньше, обновится 0 строк → `ObjectOptimisticLockingFailureException` → 409. Изменения не затирают друг друга. В ЛР 10 версия добавлена также выдачам, броням и штрафам (`V11__optimistic_versions`): двойной возврат или двойная оплата дают 409, а не дубль.

**Тесты** — JUnit 5, MockMvc, **Testcontainers** (настоящий PostgreSQL в Docker на время тестов), **JaCoCo** (отчёт о покрытии кода тестами).

## 7. ЛР 6. Spring Security и JWT

**Аутентификация** — «кто ты» (вход). **Авторизация** — «что тебе можно» (роли).

**Пользователи и роли:** таблица `users` (имя, BCrypt-хеш пароля, роль `READER`/`LIBRARIAN`/`ADMIN`, номер билета для читателя). **BCrypt** — медленная хеш-функция с солью: пароль нельзя восстановить из хеша, а подбор дорогой. Администратор создаётся при старте из `ADMIN_USERNAME` и `ADMIN_PASSWORD`.

**JWT** (JSON Web Token) — подписанный токен `header.payload.signature`. Внутри: `sub` (имя), `roles`, `cardNumber` (у читателя), `iat`, `exp`. Подписан HMAC SHA-256 ключом `JWT_SECRET`. Сервер не хранит сессию: он проверяет подпись и срок в каждом запросе (STATELESS). Срок жизни — 15 минут. **Refresh-токен** (доп. задание) — случайная строка на 7 дней, в БД хранится только её хеш; `POST /api/auth/refresh` выдаёт новую пару, старый refresh становится недействительным.

**Две линии защиты:**
1. `SecurityFilterChain` — правила по адресам (`/api/admin/**` — ADMIN).
2. `@PreAuthorize` на методах сервиса — даже если метод вызовет веб-страница или другой код, проверка сработает. Пример: `GET /api/loans/{id}` — библиотекарь, админ или **владелец** выдачи (проверка через компонент `LoanSecurity` в выражении `@PreAuthorize`).

**Отказы:** 401 (нет токена, истёк, чужая подпись) и 403 (нет прав) — в ProblemDetail. Неверное имя и неверный пароль дают одинаковый ответ, чтобы нельзя было узнать, какие имена существуют.

## 8. ЛР 7. Внешний сервис, многопоточность, файлы, фон

| Тема | Что сделано | Ключевые слова |
|---|---|---|
| Внешний сервис | `GET /api/books/{isbn}/details` — данные Open Library через `RestClient` | тайм-ауты 2 с / 3 с; 404 → 404, 5xx → 502, тайм-аут → 504 |
| Кэш | `@Cacheable` + Caffeine, 10 минут | повторный запрос не идёт наружу |
| Параллельность | `POST /api/books/details/batch` до 20 ISBN | `CompletableFuture`, виртуальные потоки Java 21, общий тайм-аут 5 с |
| Гонки | счётчик просмотров на `HashMap` терял приращения → `ConcurrentHashMap.merge`; две выдачи последнего экземпляра → `@Lock(PESSIMISTIC_WRITE)` | `SELECT … FOR UPDATE` |
| Файлы | обложки PNG/JPEG до 2 МБ, тип по первым байтам; импорт CSV | 413, 415 |
| Расписание | ежедневный отчёт о просрочках в CSV; защита от path traversal | `@Scheduled(cron)`, `normalize` + `startsWith` |
| `@Async` | миниатюра обложки 200 px в фоне | свой пул потоков, прокси |
| Доп. | `@Retryable`: до 3 попыток только на 5xx и тайм-аутах | растущая задержка |

**Главное для ЛР 10:** пессимистическая блокировка строки книги (`BookRepository.findByIsbnForUpdate`) теперь используется ещё и в бронировании — см. раздел 17.

## 9. ЛР 8. Веб-интерфейс, HTMX, WebSocket

- **Thymeleaf** — сервер собирает HTML-страницы (`templates/`), контроллеры страниц (`*PageController`) вызывают тот же сервисный слой.
- **HTMX** — частичное обновление страницы без своего JavaScript: атрибуты `hx-get`, `hx-post`, `hx-target`, `hx-swap`; сервер по заголовку `HX-Request` отдаёт фрагмент шаблона. Полный разбор — [HTMX_GUIDE.md](HTMX_GUIDE.md).
- **Вторая цепочка безопасности** для веба: вход через форму `/login`, сессия, CSRF-защита. API-цепочка с JWT стоит первой (`@Order(1)`, `securityMatcher("/api/**")`).
- **Формы**: `@Valid`, ошибки под полями, PRG (редирект после POST) и flash-сообщение, конфликт `@Version` на форме.
- **WebSocket + STOMP**: при выдаче и возврате сервис публикует событие; `@TransactionalEventListener(AFTER_COMMIT)` рассылает его в `/topic/loans`, и таблица выдач обновляется у всех библиотекарей.
- **Личная очередь** `/user/queue/notifications` (`convertAndSendToUser`) — сообщения только конкретному пользователю. **В ЛР 10 через неё приходит уведомление о закреплении брони.**

## 10. ЛР 9. Docker и эксплуатация

- **Dockerfile** многоэтапный: сборка на JDK, итог на JRE Alpine; слои Spring Boot (зависимости раньше кода); непривилегированный пользователь; образ около 289 МБ.
- **Compose**: PostgreSQL с healthcheck `pg_isready`, приложение стартует после `service_healthy`; секреты из `.env`; именованные тома для БД и файлов; Prometheus и Grafana.
- **Профили** dev (SQL, debug, Swagger) и prod (INFO, JSON-журнал ECS, без Swagger).
- **`AppProperties`** — все настройки `app.*` в одном record с проверкой при старте. В ЛР 10 добавлены `app.reservations.hold-days=3` и `app.reservations.expiry-cron`.
- **Actuator**: health (детали — только ADMIN), liveness/readiness, info, метрики; в prod — на отдельном порту 9091.
- **Метрики**: выдачи по категориям, отказы по причинам (в ЛР 10 добавилась причина `unpaid_fines`), активные выдачи, время Open Library.
- **`X-Request-Id`** → MDC → каждая строка журнала и каждый ProblemDetail.
- **Graceful shutdown** 20 с.

---

# Часть II. Новое в ЛР 10

## 11. Схема БД после ЛР 10

Миграции: `V1__init` … `V7__refresh_tokens` — прошлые лабы. В ЛР 10:

| Миграция | Что создаёт |
|---|---|
| `V8__reservations.sql` | таблица `reservations` (брони) |
| `V9__fines.sql` | таблица `fines` (штрафы) |
| `V10__audit_log.sql` | таблица `audit_log` (журнал действий) |
| `V11__optimistic_versions.sql` | столбец `version` у `loans`, `reservations`, `fines` |

```mermaid
erDiagram
    books ||--o{ loans : "выдаётся"
    books ||--o{ reservations : "бронируется"
    readers ||--o{ loans : "берёт"
    readers ||--o{ reservations : "бронирует"
    readers ||--o{ fines : "платит"
    loans ||--o| fines : "порождает"
    readers ||--o| users : "учётная запись"
    reservations {
        bigint id PK
        varchar book_isbn FK
        varchar card_number FK
        timestamptz created_at
        varchar status "WAITING HELD FULFILLED CANCELLED EXPIRED"
        date held_until
        int version
    }
    fines {
        bigint id PK
        bigint loan_id FK "UNIQUE"
        varchar card_number FK
        varchar book_isbn
        varchar book_title
        int days_overdue
        numeric amount "10,2"
        date accrued_on
        date paid_on
        int version
    }
    audit_log {
        bigint id PK
        timestamptz created_at
        varchar username
        varchar action
        varchar entity_type
        varchar entity_id
        varchar description
    }
```

`audit_log` намеренно **без внешних ключей**: запись «книга удалена» должна пережить удаление книги.

---

## 12. Задание 1. Бронирование

### 12.1. Требования своими словами

1. Если у книги **нет свободных экземпляров**, читатель может её забронировать: `POST /api/me/reservations` или кнопка «Забронировать» на карточке книги.
2. Не больше **1 активной брони на книгу** и **3 активных броней всего** у одного читателя.
3. Брони образуют **очередь по времени создания** (кто раньше, тот первый).
4. Когда книгу возвращают, она **закрепляется за первым в очереди на 3 дня**. Выдать её другому в это время нельзя.
5. Читатель получает **уведомление о закреплении** в личную очередь WebSocket.
6. **Ежедневная задача** снимает истёкшие закрепления и передаёт книгу следующему.
7. Читатель может **отменить свою бронь**; библиотекарь видит **очередь по каждой книге**.

### 12.2. Теория: бронь как конечный автомат

У брони есть **статус**, и он меняется только по определённым переходам. Это **конечный автомат** (state machine). Удобно, потому что в любой момент ясно, что с бронью можно делать.

```
                  reserve()
                     │
                     ▼
               ┌──────────┐   cancel()    ┌───────────┐
               │ WAITING  │──────────────►│ CANCELLED │
               │ в очереди│               └───────────┘
               └────┬─────┘                     ▲
   экземпляр        │ hold(heldUntil)           │ cancel()
   освободился      ▼                           │
               ┌──────────┐─────────────────────┘
               │   HELD   │   expire() (срок прошёл)  ┌─────────┐
               │закреплена│──────────────────────────►│ EXPIRED │
               └────┬─────┘                           └─────────┘
                    │ fulfill() — книгу выдали этому читателю
                    ▼
               ┌───────────┐
               │ FULFILLED │
               └───────────┘
```

- **Активные** статусы — `WAITING` и `HELD` (`ReservationStatus.ACTIVE`). Только они учитываются в лимитах и очереди.
- Переходы реализованы методами сущности `entity/Reservation` (`hold`, `cancel`, `expire`, `fulfill`). Недопустимый переход (например, отменить уже выданную) → исключение → 409.

### 12.3. Как ограничения защищены на уровне БД (`V8__reservations.sql`)

```sql
CREATE TABLE reservations (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    book_isbn   VARCHAR(13) NOT NULL REFERENCES books (isbn) ON DELETE CASCADE,
    card_number VARCHAR(7)  NOT NULL REFERENCES readers (card_number),
    created_at  TIMESTAMPTZ NOT NULL,
    status      VARCHAR(16) NOT NULL
        CHECK (status IN ('WAITING', 'HELD', 'FULFILLED', 'CANCELLED', 'EXPIRED')),
    held_until  DATE,
    CHECK (status <> 'HELD' OR held_until IS NOT NULL)          -- закреплённая обязана иметь срок
);

CREATE UNIQUE INDEX ux_reservations_active_reader_book
    ON reservations (book_isbn, card_number) WHERE status IN ('WAITING', 'HELD');

CREATE INDEX idx_reservations_queue ON reservations (book_isbn, status, created_at, id);
CREATE INDEX idx_reservations_held_until ON reservations (held_until) WHERE status = 'HELD';
```

- **Частичный уникальный индекс** (`... WHERE status IN ('WAITING','HELD')`) — уникальность пары «книга + читатель» только среди **активных** броней. Старые отменённые и выполненные брони не мешают забронировать ту же книгу снова. Даже если в коде будет ошибка или придут два одновременных запроса, БД не даст создать вторую активную бронь (→ `DataIntegrityViolationException` → 409).
- `CHECK` на статус и на `held_until` — данные не могут оказаться в бессмысленном состоянии.
- `idx_reservations_queue` — индекс ровно под запрос «первый ожидающий по книге в порядке времени».
- Частичный индекс по `held_until` — для ночной задачи «найти истёкшие закрепления».

### 12.4. Создание брони (`service/ReservationService.reserve`)

```java
@PreAuthorize("hasRole('READER')")
@Transactional
public Reservation reserve(String cardNumber, Isbn isbn) {
    Book book = lockBook(isbn);                                    // SELECT … FOR UPDATE строки книги
    Reader reader = readers.findForUpdate(cardNumber).orElseThrow(...);   // и строки читателя
    if (loans.existsByReaderCardNumberAndBookIsbnAndReturnedOnIsNull(cardNumber, isbn))
        throw new ReservationException("Книга «...» уже у вас на руках");
    if (reservations.findFirstByBookIsbnAndReaderCardNumberAndStatusIn(isbn, cardNumber, ACTIVE).isPresent())
        throw new ReservationException("У вас уже есть активная бронь на книгу «...»");      // 1 на книгу
    if (reservations.countByReaderCardNumberAndStatusIn(cardNumber, ACTIVE) >= MAX_ACTIVE)  // MAX_ACTIVE = 3
        throw new ReservationException("Нельзя иметь больше 3 активных броней");
    if (freeCopies(book) > 0)
        throw new ReservationException("У книги есть свободные экземпляры — бронь не нужна...");
    return reservations.save(new Reservation(book, reader, Instant.now(clock)));         // статус WAITING
}
```

- Номер билета берётся **из учётной записи вошедшего читателя** (`MeController`), а не из тела запроса: забронировать от чужого имени нельзя.
- **Блокировка строки читателя** (`findForUpdate`): два одновременных запроса одного читателя иначе могли бы оба увидеть «2 брони» и создать 4-ю. С блокировкой второй ждёт первого и видит уже 3.
- Время — через бин `Clock` (в тестах `Clock.fixed`), поэтому очередь и сроки проверяются детерминированно.

**Сколько экземпляров свободно:**

```java
public long freeCopies(Book book) {
    return book.getCopies()
         - loans.countByBookIsbnAndReturnedOnIsNull(book.getIsbn())                         // на руках
         - reservations.countByBookIsbnAndStatus(book.getIsbn(), ReservationStatus.HELD);   // закреплены
}
```

Закреплённый экземпляр физически на полке, но выдать его можно только тому, за кем он закреплён.

### 12.5. Закрепление при возврате (`assignFreeCopies`)

`LibraryService.returnBook` после закрытия выдачи вызывает `reservations.assignFreeCopies(book, date)`:

```java
public List<Reservation> assignFreeCopies(Book book, LocalDate today) {
    long free = freeCopies(book);
    while (free > 0) {
        var next = reservations.findFirstByBookIsbnAndStatusOrderByCreatedAtAscIdAsc(book.getIsbn(), WAITING);
        if (next.isEmpty()) break;                                  // очередь пуста
        Reservation reservation = next.get();
        reservation.hold(today.plusDays(holdDays - 1L));           // holdDays = 3: D, D+1, D+2 включительно
        reservations.saveAndFlush(reservation);
        events.publishEvent(new ReservationHeldEvent(reservation.getId(), isbn, title, card, heldUntil));
        free--;
    }
}
```

- **Очередь** — `ORDER BY created_at ASC, id ASC`: кто раньше забронировал, тот первый. `id` — на случай одинакового времени.
- **Цикл `while`**: если освободилось несколько экземпляров (например, библиотекарь увеличил число экземпляров), каждый уходит следующему в очереди.
- **«На 3 дня»** = день закрепления и ещё два: при возврате 10-го числа `held_until = 12`, забрать можно 10, 11 и 12-го включительно; ночью на 13-е закрепление снимается.
- Тот же метод вызывается, когда меняется число экземпляров книги (`updateBook`) и когда отменяют закреплённую бронь.

### 12.6. Выдать закреплённую книгу можно только «своему»

В правиле о свободных экземплярах (`LibraryService.issueValidated`):

```java
long onLoan = loanRepository.countByBookIsbnAndReturnedOnIsNull(book.getIsbn());
long heldForOthers = reservations.heldForOthers(book.getIsbn(), cardNumber);   // закреплены за ДРУГИМИ
if (onLoan + heldForOthers >= book.getCopies()) {
    throw new BookUnavailableException(heldForOthers > 0
        ? "Свободные экземпляры книги «...» закреплены за читателями из очереди броней"
        : "Нет свободных экземпляров книги «...»");                              // → 409
}
...
reservations.fulfill(book.getIsbn(), cardNumber);    // бронь этого читателя → FULFILLED
```

Свой закреплённый экземпляр не мешает выдаче этому читателю, а чужой — мешает.

### 12.7. Уведомление о закреплении (`service/ReservationNotifier`)

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void onHeld(ReservationHeldEvent event) {
    var user = users.findByReaderCardNumber(event.cardNumber());
    if (user.isEmpty()) return;                                      // читатель без учётной записи
    String text = "Книга «" + event.title() + "» закреплена за вами до " + event.heldUntil()
            + " включительно — заберите её в библиотеке";
    messaging.convertAndSendToUser(user.get().getUsername(), "/queue/notifications", new Notification(...));
}
```

Используется **личная очередь из доп. задания ЛР 8**. Сообщение уходит **только после коммита**: если возврат откатился, читатель не получит ложное «закреплено». У читателя на любой странице всплывает окно (`static/js/app.js`).

### 12.8. Ночная задача (`service/ReservationExpiryJob`)

```java
@Scheduled(cron = "${app.reservations.expiry-cron}")     // по умолчанию 0 0 1 * * * — в 01:00
public int run() {
    return reservations.expireHolds(LocalDate.now(clock));
}
```

`expireHolds(today)` находит брони `HELD` с `held_until < today`, переводит каждую в `EXPIRED` и для её книги снова вызывает `assignFreeCopies` — экземпляр уходит следующему в очереди, и тот тоже получает уведомление.

### 12.9. API и страницы

| Кто | Что | Адрес |
|---|---|---|
| READER | создать бронь | `POST /api/me/reservations` `{"isbn":"..."}` → 201 |
| READER | мои брони (статус, место в очереди, срок закрепления) | `GET /api/me/reservations` |
| READER | отменить свою | `DELETE /api/me/reservations/{id}` → 204 |
| LIBRARIAN, ADMIN | очередь одной книги / всех | `GET /api/reservations?isbn=...` / `GET /api/reservations` |
| веб: READER | кнопка «Забронировать» на карточке, когда свободных нет; «Мои книги» — брони и кнопка «Отменить» | `/books/{isbn}`, `/me/loans` |
| веб: LIBRARIAN | очередь броней на карточке книги | `/books/{isbn}` |

Ошибки правил (вторая бронь, четвёртая бронь, есть свободные экземпляры) — `ReservationException` → **409** ProblemDetail.

### 12.10. Тесты

- `ReservationServiceTest` — **модульные** тесты правил: бронь только когда все экземпляры на руках; при свободном экземпляре — конфликт; вторая бронь на ту же книгу и четвёртая всего — конфликт; книга уже на руках — конфликт; закрепление первого в очереди на 3 дня с событием; отмена закреплённой передаёт экземпляр следующему; истечение закрепления и передача следующему; место в очереди; недопустимые переходы статусов.
- `ReservationIntegrationTest` — **интеграционный** на PostgreSQL: возврат закрепляет книгу за первым в очереди и уведомление получает только он; истёкшее закрепление переходит к следующему, отмена освобождает место; бронь при свободных экземплярах → 409 и проверка ролей.

---

## 13. Задание 2. Штрафы

### 13.1. Требования

1. При возврате **с просрочкой** начисляется штраф: **ставка за день × дни просрочки**. Ставка — в enum `ReaderCategory`.
2. Деньги в БД — `numeric(10,2)`, в Java — `BigDecimal`.
3. **Шестое правило выдачи:** есть неоплаченные штрафы → 409.
4. `POST /api/fines/{id}/pay` — оплату отмечает библиотекарь.
5. Читатель видит свои штрафы на «Мои книги».
6. `GET /api/reports/fines?year=...` — начислено и оплачено по месяцам (SQL с группировкой).

### 13.2. Теория: почему деньги не в `double`

`double` хранит числа в **двоичной** дроби, и большинство десятичных дробей (0.1, 0.2) в ней записать точно нельзя:

```java
System.out.println(0.1 + 0.2);                                       // 0.30000000000000004
System.out.println(new BigDecimal("0.1").add(new BigDecimal("0.2"))); // 0.3
```

Для денег ошибка в копейку недопустима. **`BigDecimal`** хранит десятичное число точно (целое значение + масштаб — число знаков после запятой). Правила работы:
- создавать из **строки** (`new BigDecimal("5.00")`), а не из `double`;
- округлять явно: `setScale(2, RoundingMode.HALF_UP)`;
- сравнивать `compareTo`, а не `equals` (`equals` учитывает масштаб: `5.0` ≠ `5.00`).

В PostgreSQL парный тип — **`numeric(10,2)`**: до 10 цифр, из них 2 после запятой, хранится точно.

### 13.3. Ставка в `ReaderCategory`

```java
public enum ReaderCategory {
    STUDENT(14, 3, "5.00"),
    TEACHER(30, 10, "3.00"),
    GUEST(7, 1, "10.00");

    ReaderCategory(int loanDays, int maxBooks, String finePerDay) {
        ...
        this.finePerDay = new BigDecimal(finePerDay);           // из строки — точно
    }

    public BigDecimal fineFor(long daysOverdue) {
        if (daysOverdue <= 0) throw new IllegalArgumentException(...);
        return finePerDay.multiply(BigDecimal.valueOf(daysOverdue)).setScale(2, RoundingMode.HALF_UP);
    }
}
```

Все правила категории (срок, лимит, ставка) в одном месте. Новая категория — одна строка.

Пример: студент вернул книгу на 4 дня позже срока → `5.00 × 4 = 20.00` сом.

### 13.4. Таблица (`V9__fines.sql`)

```sql
CREATE TABLE fines (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_id      BIGINT UNIQUE REFERENCES loans (id) ON DELETE SET NULL,  -- один штраф на выдачу
    card_number  VARCHAR(7)    NOT NULL REFERENCES readers (card_number),
    book_isbn    VARCHAR(13)   NOT NULL,                                  -- копия, без FK
    book_title   VARCHAR(255)  NOT NULL,
    days_overdue INT           NOT NULL CHECK (days_overdue > 0),
    amount       NUMERIC(10,2) NOT NULL CHECK (amount > 0),
    accrued_on   DATE          NOT NULL,
    paid_on      DATE,                                                    -- NULL = не оплачен
    CHECK (paid_on IS NULL OR paid_on >= accrued_on)
);
CREATE INDEX idx_fines_unpaid ON fines (card_number) WHERE paid_on IS NULL;
CREATE INDEX idx_fines_accrued_on ON fines (accrued_on);
CREATE INDEX idx_fines_paid_on ON fines (paid_on) WHERE paid_on IS NOT NULL;
```

- `loan_id UNIQUE` — за одну выдачу не может быть двух штрафов.
- Название и ISBN книги хранятся **копией**: штраф остаётся корректным, даже если книгу потом удалят из каталога.
- Частичный индекс `idx_fines_unpaid` — быстрая проверка шестого правила «есть ли неоплаченные у читателя».

### 13.5. Начисление при возврате (`service/FineService.accrueIfLate`)

```java
@Transactional
public Optional<Fine> accrueIfLate(Loan loan, LocalDate returnedOn) {
    if (!returnedOn.isAfter(loan.getDueOn())) {
        return Optional.empty();                         // вовремя — штрафа нет
    }
    Fine fine = fines.save(Fine.forLateReturn(loan, returnedOn));   // дни = returnedOn − dueOn, сумма = категория.fineFor(дни)
    return Optional.of(fine);
}
```

Вызывается из `LibraryService.returnBook` **в той же транзакции**, что и возврат.

### 13.6. Шестое правило выдачи

```java
if (fines.hasUnpaid(cardNumber)) {                       // EXISTS(... WHERE card_number=? AND paid_on IS NULL)
    metrics.rejected("unpaid_fines");                    // метрика отказов ЛР 9
    throw new UnpaidFinesException("У читателя " + cardNumber
            + " есть неоплаченные штрафы — выдача невозможна до оплаты");   // → 409
}
```

Проверяется сразу после просрочки: оба правила о долгах читателя, и это сообщение важнее, чем про лимит или экземпляры.

### 13.7. Оплата (`FineService.pay`)

```java
@PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
@Transactional
public Fine pay(long id, LocalDate date) {
    Fine fine = fines.findWithReaderById(id).orElseThrow(() -> new NotFoundException("Штраф №" + id + " не найден"));
    fine.pay(date);                    // уже оплачен → IllegalStateException → 409
    Fine saved = fines.save(fine);     // @Version: две одновременные оплаты → вторая 409
    audit.record(AuditAction.FINE_PAID, "FINE", id, "Оплачен штраф ...");
    return saved;
}
```

Читатель не может отметить оплату сам: `@PreAuthorize` и правило `/api/fines/**` пускают только персонал.

### 13.8. Отчёт по месяцам (`repository/ReportRepository.finesByMonth`)

```sql
SELECT month, SUM(accrued) AS accrued, SUM(paid) AS paid
FROM (
    SELECT CAST(EXTRACT(MONTH FROM accrued_on) AS INT) AS month, amount AS accrued, 0 AS paid
    FROM fines
    WHERE accrued_on >= MAKE_DATE(:year, 1, 1) AND accrued_on < MAKE_DATE(:year + 1, 1, 1)
    UNION ALL
    SELECT CAST(EXTRACT(MONTH FROM paid_on) AS INT), 0, amount
    FROM fines
    WHERE paid_on >= MAKE_DATE(:year, 1, 1) AND paid_on < MAKE_DATE(:year + 1, 1, 1)
) AS t
GROUP BY month
ORDER BY month
```

Как читать:
1. Первая часть — каждое **начисление** как строка «месяц начисления, сумма в колонке `accrued`, 0 в `paid`».
2. Вторая часть — каждая **оплата** как строка «месяц оплаты, 0, сумма в `paid`».
3. `UNION ALL` склеивает обе части (без удаления одинаковых строк — они нужны для суммы).
4. `GROUP BY month` + `SUM` — по каждому месяцу сумма начислений и сумма оплат.

Почему так: штраф, начисленный в декабре и оплаченный в январе, должен попасть в начисления декабря и в оплаты января. Условие — **диапазон дат**, а не `EXTRACT(YEAR ...) = :year`, чтобы работали индексы `idx_fines_accrued_on` и `idx_fines_paid_on`. Год передаётся параметром `:year` через `JdbcClient` — SQL-инъекция невозможна.

Ответ `GET /api/reports/fines?year=2026` (пример):

```json
[{"month":11,"accrued":20.00,"paid":0.00},
 {"month":12,"accrued":35.00,"paid":20.00}]
```

### 13.9. API, страницы и тесты

| Кто | Что | Адрес |
|---|---|---|
| READER | мои штрафы | `GET /api/me/fines`; веб: блок на «Мои книги» |
| LIBRARIAN, ADMIN | список штрафов (одного читателя, только неоплаченные) | `GET /api/fines?cardNumber=&unpaid=true` |
| LIBRARIAN, ADMIN | отметить оплату | `POST /api/fines/{id}/pay`; веб: кнопка «Отметить оплату» на `/loans` (HTMX) |
| LIBRARIAN, ADMIN | отчёт по месяцам | `GET /api/reports/fines?year=` |

Тесты:
- `FineServiceTest` — сумма = ставка × дни; дни ≤ 0 отклоняются; возврат вовремя или раньше — без штрафа; поздний возврат — штраф по ставке категории; оплата неизвестного — 404; повторная оплата — конфликт; оплата раньше начисления отклоняется; поиск по читателю и только неоплаченных.
- `FineIntegrationTest` — на PostgreSQL: возврат с просрочкой → штраф → выдача блокирована до оплаты → оплата → выдача проходит, плюс отчёт по месяцам; возврат вовремя — без штрафа.

---

## 14. Задание 3. Журнал действий

### 14.1. Требования

Таблица `audit_log`: время, пользователь, действие, тип и id объекта, описание. Действия: `BOOK_CREATED`, `BOOK_UPDATED`, `BOOK_DELETED`, `LOAN_ISSUED`, `LOAN_RETURNED`, `FINE_PAID`, `USER_CREATED`. **Запись в той же транзакции, что и действие: откат действия — нет записи.** Просмотр: `GET /api/admin/audit` и страница админа с фильтрами по пользователю, действию, периоду и пагинацией.

### 14.2. Теория: зачем журнал и почему в той же транзакции

**Журнал действий** (audit trail) отвечает на вопрос «кто, что и когда сделал»: кто удалил книгу, кто отметил оплату штрафа. Он полезен, только если **точно совпадает с реальностью**.

| Вариант | Проблема |
|---|---|
| в отдельной транзакции (`REQUIRES_NEW`) | выдача откатилась, а запись «выдана книга» осталась — журнал врёт |
| после коммита (событие `AFTER_COMMIT`) | действие прошло, а запись не сохранилась (например, упала БД) — журнал неполный |
| **в той же транзакции (наш вариант)** | запись и действие сохраняются или откатываются **вместе** |

### 14.3. Как сделано (`service/AuditService`)

```java
@Transactional(propagation = Propagation.MANDATORY)
public void record(AuditAction action, String entityType, Object entityId, String description) {
    recordAs(currentUser(), action, entityType, entityId, description);
}

static String currentUser() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null || auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated()
            ? "system" : auth.getName();
}
```

- **`Propagation.MANDATORY`** — метод **обязан** вызываться внутри уже открытой транзакции. Если транзакции нет, Spring сразу бросит исключение. Так невозможно случайно записать журнал отдельно от действия.
- Пользователь берётся из `SecurityContext` — того, кто сейчас вошёл. Для фоновых задач пишется `system`. При регистрации читателя (он ещё не вошёл) используется `recordAs(username, ...)` — автор записи сам новый пользователь.
- Время — через `Clock`.

**Где вызывается:** `LibraryService` (книги, выдачи, возвраты), `FineService.pay` (`FINE_PAID`), `AuthService` (регистрация читателя и создание библиотекаря — `USER_CREATED`). Например, в `returnBook`:

```java
audit.record(AuditAction.LOAN_RETURNED, "LOAN", returned.getId(),
        "Возврат «" + book.getTitle() + "» читателем R-00001, штраф 20.00 сом за 4 дн.");
```

**Таблица (`V10__audit_log.sql`):** `action` с `CHECK` по списку из 7 действий; объект хранится строками `entity_type` + `entity_id` **без внешнего ключа** — запись `BOOK_DELETED` переживает удаление книги; индексы по `created_at DESC`, `username`, `action` — под фильтры страницы.

### 14.4. Просмотр (только ADMIN)

```java
@PreAuthorize("hasRole('ADMIN')")
@Transactional(readOnly = true)
public Page<AuditEntry> search(String username, AuditAction action, LocalDate from, LocalDate to, Pageable pageable) {
    if (from != null && to != null && from.isAfter(to))
        throw new IllegalArgumentException("Начало периода (from) позже конца (to)");      // → 400
    Instant start = from == null ? null : from.atStartOfDay(clock.getZone()).toInstant();
    Instant end = to == null ? null : to.plusDays(1).atStartOfDay(clock.getZone()).toInstant();   // to включительно
    return repository.findAll(AuditRepository.filter(username, action, start, end), pageable);
}
```

- Фильтры строятся **Specifications** (как каталог в ЛР 5): условие добавляется, только если параметр задан.
- Период `from..to` включительно: конец — начало следующего дня.
- REST: `GET /api/admin/audit?username=&action=&from=&to=&page=&size=`.
- Веб: страница `/admin/audit` (`web/AuditPageController`) с теми же фильтрами и пагинацией.

**Тест** `AuditIntegrationTest`: действия записываются с правильным пользователем, а **при откате действия записи нет**.

---

## 15. Задание 4. Качество

| Требование | Как выполнено |
|---|---|
| `mvnw verify` зелёный | `./mvnw clean verify`: **385 тестов, 0 падений** |
| Покрытие строк ≥ 70 % | **91,0 %**. JaCoCo в `pom.xml`, правило `check`: `LINE COVEREDRATIO ≥ 0.70` (инструкции и ветви ≥ 0.60) — если меньше, `verify` падает |
| Без предупреждений компилятора | `maven-compiler-plugin` с `-Xlint:all` и `<failOnWarning>true</failOnWarning>`: любое предупреждение ломает сборку |
| Пакеты строго по слоям | `entity`, `repository`, `service`, `web`, `config`; в корне только `LibraryApplication` |
| Контроллеры не ходят в репозитории | только через сервисы |
| Все ошибки — ProblemDetail | новые исключения (`ReservationException`, `UnpaidFinesException`) наследуют `LibraryException` → 409 через `ApiExceptionHandler`; во всех — `requestId` |

**Что такое покрытие.** JaCoCo во время тестов отмечает, какие строки кода выполнились хотя бы раз. 91 % строк — значит 9 % ни разу не выполнились ни в одном тесте. Покрытие не доказывает правильность, но показывает, какой код вообще не проверялся. Отчёт: `target/site/jacoco/index.html`.

**Виды тестов:**
- **модульные** (`*ServiceTest`) — правила без БД, с заглушками и `Clock.fixed`, быстрые;
- **срез веба** (`@WebMvcTest`) — контроллеры и коды ответов;
- **интеграционные** (`*IntegrationTest`, `LastCopyRaceTest`) — настоящий PostgreSQL в Testcontainers;
- **матрица безопасности** (`SecurityMatrixTest`) — `@ParameterizedTest`: «роль × эндпоинт → код ответа».

---

## 16. Задания 5–6. README и демонстрация

**README** (`library/README.md`): назначение и функции; технологии и версии; схема слоёв и схема БД (mermaid); запуск `docker compose up` и все переменные окружения; роли и права; демо-учётки (без пароля админа) и примеры запросов; тесты; решение проблем; история лаб.

**Демонстрация** по сценарию методички проверена на пустой БД. Скрипт `docs/lab10/demo.sh` проходит все шаги через REST:

```bash
bash docs/lab10/demo.sh
```

Запускать из каталога `library/` при поднятом `docker compose`. Пошаговый ручной сценарий — раздел 19 и глава 9 `LAB10_COMPLETE_GUIDE.md`.

---

## 17. Параллельные запросы: какие блокировки где

Это частый вопрос на итоговой защите. Сводка:

| Ситуация | Опасность | Защита |
|---|---|---|
| Два библиотекаря выдают последний экземпляр | 2 выдачи на 1 книгу | **пессимистическая** блокировка строки книги `SELECT … FOR UPDATE` в начале выдачи (ЛР 7); второй ждёт и получает 409 |
| Возврат с закреплением и параллельная выдача той же книги | книга уходит мимо очереди | возврат тоже начинается с блокировки строки книги |
| Один читатель шлёт 2 брони одновременно | обход лимита 3 брони | блокировка строки читателя `readers.findForUpdate` |
| Две одинаковые брони одновременно | две активные брони на одну книгу | частичный уникальный индекс `ux_reservations_active_reader_book` |
| Двойной возврат одной выдачи | два штрафа, два закрепления | **оптимистическая** `@Version` у `loans` (`V11`) + `saveAndFlush` раньше вставки штрафа → 409 |
| Две оплаты одного штрафа | двойная запись в журнал | `@Version` у `fines` + проверка «уже оплачен» → 409 |
| Два библиотекаря правят одну книгу | второй затирает первого | `@Version` у `books` (ЛР 5) → 409 / сообщение на форме |

**Пессимистическая** — сразу блокирует строку, второй **ждёт**. Нужна, когда решение зависит от подсчёта других строк (число выдач), а сама строка книги не меняется. **Оптимистическая** — не блокирует, а при записи проверяет версию; второй получает **ошибку**. Подходит, когда меняется сама строка и конфликты редки.

---

## 18. Тесты

`./mvnw clean verify` → **385 тестов, 0 падений**, покрытие строк **91,0 %** (порог 70 %).

Тесты ЛР 10:

| Класс | Что проверяет |
|---|---|
| `ReservationServiceTest` | правила брони, очередь, закрепление на 3 дня, истечение, отмена, переходы статусов (раздел 12.10) |
| `ReservationIntegrationTest` | на PostgreSQL: возврат → закрепление → уведомление только владельцу; истечение и отмена; 409 и роли |
| `FineServiceTest` | сумма штрафа в `BigDecimal`, вовремя — без штрафа, повторная оплата, поиск |
| `FineIntegrationTest` | возврат с просрочкой → штраф → выдача заблокирована → оплата → выдача; отчёт по месяцам |
| `AuditIntegrationTest` | записи действий с пользователем; откат действия — записи нет |
| `SecurityMatrixTest` | + новые эндпоинты в матрице «роль × адрес → код» |

---

## 19. План защиты на 10–15 минут

Шаги совпадают со сценарием демонстрации методички.

1. **Пустая БД.** На демонстрационном стенде: `docker compose down -v` (**сотрёт все данные**), затем:

   ```bash
   docker compose up --build -d
   docker compose ps          # db и app — healthy
   ```

2. **Пользователи.** Зарегистрировать двух читателей через страницу `/register` (или `POST /api/auth/register`). Админ создан при старте из `.env`. Админ создаёт библиотекаря: `POST /api/admin/librarians`. Войти библиотекарем и админом.
3. **Книга.** Библиотекарь добавляет книгу с **1 экземпляром** (например, ISBN `9780134685991`), загружает обложку, открывает `GET /api/books/9780134685991/details` — данные Open Library.
4. **Выдача и бронь.** Выдать книгу читателю 1 на странице `/loans`. Читатель 2 открывает карточку книги — есть кнопка «Забронировать», нажимает.
5. **Возврат и уведомление в реальном времени.** Читатель 2 открыт в браузере. Библиотекарь возвращает книгу — у читателя 2 сразу всплывает «Книга закреплена за вами до …». Попытка выдать книгу читателю 1 → ошибка «закреплены за читателями из очереди». Выдача читателю 2 → успех, бронь `FULFILLED`.
6. **Штраф.** Нужна просроченная выдача; через API выдачу «в прошлом» не создать, поэтому демо-скрипт вставляет её в БД через `psql` (выдана 25 дней назад со сроком 11 дней назад). Возврат → начислен штраф. Новая выдача этому читателю → 409 «неоплаченные штрафы». Читатель пытается оплатить сам → 403. Библиотекарь оплачивает → выдача проходит.
7. **Отчёты и журнал.** `GET /api/reports/fines?year=2026`; админ открывает `/admin/audit` и фильтрует по `LOAN_RETURNED`.
8. **Эксплуатация.**

   ```bash
   docker compose exec -T app wget -qO- localhost:9091/actuator/health
   docker compose exec -T app wget -qO- localhost:9091/actuator/metrics/library.loans.rejected
   ```

9. **Качество.** `target/site/jacoco/index.html` — 91 %.

Быстрый вариант шагов 2–7 — `bash docs/lab10/demo.sh`.

---

## 20. Вопросы преподавателя и ответы

### Про ЛР 10

**Как устроена очередь броней?**
Брони одной книги со статусом `WAITING`, отсортированные по `created_at`, а при равенстве — по `id`. При освобождении экземпляра первая из них переходит в `HELD` с `held_until = сегодня + 2` (3 дня включительно).

**Почему нельзя забронировать книгу, если она есть на полке?**
Бронь нужна только когда свободных экземпляров нет — иначе библиотекарь просто выдаст книгу. Так требует методичка.

**Как ограничены «1 на книгу» и «3 всего»?**
Проверки в `ReservationService.reserve` под блокировкой строк книги и читателя, плюс частичный уникальный индекс в БД для «1 на книгу» — даже при ошибке в коде БД не даст дубль.

**Что если закреплённую книгу никто не забрал?**
Ночная задача `ReservationExpiryJob` (01:00) переводит бронь в `EXPIRED` и закрепляет экземпляр за следующим в очереди. Он тоже получает уведомление.

**Почему уведомление отправляется после COMMIT?**
Если отправить его внутри транзакции, а она откатится, читатель получит сообщение о закреплении, которого нет. `@TransactionalEventListener(AFTER_COMMIT)` вызывает слушателя только после успешного коммита.

**Как уведомление попадает только нужному читателю?**
`convertAndSendToUser(username, "/queue/notifications", ...)` — Spring отправляет только в WebSocket-сессии этого пользователя. Канал сделан в доп. задании ЛР 8.

**Почему деньги не в `double`?**
`double` не хранит десятичные дроби точно (`0.1 + 0.2 = 0.30000000000000004`). `BigDecimal` и `numeric(10,2)` считают точно. `BigDecimal` создаём из строки и округляем явно (`HALF_UP` до 2 знаков).

**Где хранится ставка штрафа и почему там?**
В enum `ReaderCategory`, рядом со сроком и лимитом книг. Все правила категории в одном месте; новая категория — одна строка.

**Почему штраф хранит копию названия книги?**
Чтобы штраф оставался понятным, даже если книгу удалят из каталога.

**Как сделан отчёт по месяцам?**
`UNION ALL` двух выборок — начисления по месяцу начисления и оплаты по месяцу оплаты — и `GROUP BY month` с `SUM`. Фильтр по году — диапазоном дат, чтобы работали индексы. Год — параметр `:year` через `JdbcClient`, SQL-инъекция невозможна.

**Почему журнал пишется в той же транзакции, а не в отдельной?**
Журнал должен совпадать с реальностью. В отдельной транзакции запись «выдана книга» осталась бы, даже если выдача откатилась. `Propagation.MANDATORY` запрещает вызвать запись журнала вне транзакции действия.

**Почему в `audit_log` нет внешних ключей?**
Запись «книга удалена» должна пережить удаление книги. Внешний ключ запретил бы удаление или удалил бы запись каскадом.

**Кто записывается как пользователь в ночной задаче?**
`system` — там нет вошедшего пользователя в `SecurityContext`.

**Как проверяется покрытие ≥ 70 %?**
Плагин JaCoCo в `pom.xml` с правилом `check` (`LINE COVEREDRATIO ≥ 0.70`): если меньше, `mvn verify` падает.

**Как гарантируется отсутствие предупреждений компилятора?**
`-Xlint:all` включает все предупреждения, `failOnWarning` превращает любое из них в ошибку сборки.

### Про систему в целом

**Что будет, если два библиотекаря одновременно выдадут последний экземпляр?**
Выдача начинается с блокировки строки книги (`SELECT … FOR UPDATE`). Вторая транзакция ждёт первую, потом видит, что экземпляров нет, и получает 409. Это проверяет `LastCopyRaceTest` на PostgreSQL.

**Чем пессимистическая блокировка отличается от оптимистической?**
Пессимистическая сразу блокирует строку, второй ждёт. Оптимистическая (`@Version`) не блокирует, а при записи проверяет версию: изменилась — ошибка 409. См. таблицу в разделе 17.

**Чем `@PreAuthorize` отличается от правил в `SecurityFilterChain`?**
Цепочка проверяет адрес запроса. `@PreAuthorize` защищает сам метод сервиса — даже если его вызывает веб-страница, а не REST. Это вторая линия защиты.

**Зачем две цепочки безопасности?**
API — JWT без сессии, без CSRF, ошибки 401/403 в JSON. Веб — форма входа, сессия, CSRF, редирект на `/login` и страница 403. Первая цепочка (`@Order(1)`) забирает `/api/**` и `/actuator/**`, остальное — вторая.

**Почему страницы не используют REST API?**
Контроллеры страниц вызывают тот же сервисный слой напрямую — без лишнего HTTP, JSON и токена. Правила одни для обоих интерфейсов.

**Почему HTMX, а не React?**
Так требует методичка ЛР 8, и для таблиц и форм этого достаточно: сервер отдаёт HTML-фрагменты, логика и права остаются на сервере, приложение одно. REST API есть, и React-клиент можно подключить к нему без изменения бэкенда.

**Как запустить на чистой машине?**
Нужен только Docker: `cp .env.example .env`, заполнить секреты, `docker compose up --build`. Java и Maven не нужны — сборка идёт внутри образа.

**Как найти в журнале всё по одной ошибке пользователя?**
В ProblemDetail есть `requestId`. Тот же id в заголовке `X-Request-Id` и в каждой строке журнала этого запроса (MDC).

**Почему время везде через `Clock`?**
Чтобы тесты могли зафиксировать «сегодня» (`Clock.fixed`) и проверять сроки, просрочки и закрепления детерминированно.

**Почему миграции нельзя редактировать?**
Flyway запоминает контрольную сумму применённого файла. Изменённый файл не совпадёт, и старт упадёт; а на других машинах схема разойдётся. Изменения — только новой миграцией.

---

## 21. Словарь терминов

| Термин | Простыми словами |
|---|---|
| Слоистая архитектура | web → service → repository → entity; вызовы только вниз |
| DTO | объект только для передачи данных через API |
| ProblemDetail | стандартный JSON-формат ошибки (RFC 9457) |
| Миграция Flyway | SQL-файл с номером, изменяющий схему БД; применяется один раз |
| Транзакция | группа операций «всё или ничего» |
| Propagation.MANDATORY | метод можно вызвать только внутри уже открытой транзакции |
| Пессимистическая блокировка | `SELECT … FOR UPDATE`: строка заблокирована, второй ждёт |
| Оптимистическая блокировка | `@Version`: при записи проверяется, что строку не изменили; иначе 409 |
| Частичный индекс | индекс только по строкам, подходящим под `WHERE` |
| Конечный автомат | объект со статусами и разрешёнными переходами между ними |
| FIFO-очередь | первым пришёл — первым обслужен |
| `BigDecimal` | точное десятичное число в Java, для денег |
| `numeric(10,2)` | точное десятичное число в PostgreSQL: 10 цифр, 2 после запятой |
| `UNION ALL` | склеить результаты двух `SELECT` без удаления повторов |
| `GROUP BY` | сгруппировать строки и посчитать агрегаты (`SUM`, `COUNT`) по группам |
| Audit trail | журнал «кто, что и когда сделал» |
| `@TransactionalEventListener(AFTER_COMMIT)` | слушатель события, вызываемый только после успешного коммита |
| Личная очередь WebSocket | `/user/queue/...` — сообщения конкретному пользователю |
| JaCoCo | инструмент измерения покрытия кода тестами |
| Testcontainers | настоящая БД в Docker на время тестов |
| `Clock` | бин «текущего времени», подменяемый в тестах |
