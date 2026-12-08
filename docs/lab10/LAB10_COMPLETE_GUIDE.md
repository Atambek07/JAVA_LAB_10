# ЛР 10 — Итоговый проект: полное руководство

**Тема:** развитие и защита информационной системы библиотеки.
**Проект:** `LibraryProject_Lab10/library` (Maven, `kg.course:library`), репозиторий `Atambek07/JAVA_LAB_10`.
**Основа:** ЛР 9 (`JAVA_LAB_9`). ЛР 10 — последняя лабораторная, handoff следующей лабе не нужен.

Документ написан так, чтобы лабу можно было защитить, не открывая код. Примеры запросов с полными
ответами — в [`API_EXAMPLES.md`](API_EXAMPLES.md) (разделы 22–27), ответы на контрольные вопросы —
в [`LAB10_ANSWERS.md`](LAB10_ANSWERS.md), сценарий демонстрации — скрипт [`demo.sh`](demo.sh) и глава 9.

---

## Содержание

1. [Общая информация](#1-общая-информация)
2. [Архитектура и ключевые решения](#2-архитектура-и-ключевые-решения)
3. [Задание 1. Бронирование книг](#3-задание-1-бронирование-книг)
4. [Задание 2. Штрафы за просрочку](#4-задание-2-штрафы-за-просрочку)
5. [Задание 3. Журнал действий](#5-задание-3-журнал-действий)
6. [Задание 4. Качество кода](#6-задание-4-качество-кода)
7. [Задание 5. Документация](#7-задание-5-документация)
8. [Исправления по итогам критики и демонстрации](#8-исправления-по-итогам-критики-и-демонстрации)
9. [Задание 6. Сценарий демонстрации](#9-задание-6-сценарий-демонстрации)
10. [Миграции БД и схема после ЛР 10](#10-миграции-бд-и-схема-после-лр-10)
11. [Конфигурация](#11-конфигурация)
12. [Тесты и покрытие](#12-тесты-и-покрытие)
13. [Запуск с нуля](#13-запуск-с-нуля)
14. [Известные ограничения и долги](#14-известные-ограничения-и-долги)

---

## 1. Общая информация

### 1.1. Цель (из методички)

Закрепить навыки ЛР 1–9; самостоятельно спроектировать и реализовать новую функциональность во всех
слоях (база данных, сервисы, REST API, веб-интерфейс, тесты); подготовить документацию и
продемонстрировать работу системы.

### 1.2. Что реализовано

| Задание | Что сделано | Коммит |
|---|---|---|
| 4 (подготовка) | Классы разложены строго по пакетам `entity`, `repository`, `service`, `web`, `config`; удалена модель ЛР 1–2 в памяти и её тесты; контроллеры не ходят в репозитории (`ReportService`) | `633276d` |
| 1. Бронирование | Таблица `reservations` (V8), очередь по времени создания, закрепление на 3 дня, запрет выдачи закреплённого экземпляра другому, уведомление в личную очередь WebSocket, ежедневное снятие истёкших закреплений, отмена, очередь у библиотекаря; API + страницы | `3c6cff1` |
| 2. Штрафы | Таблица `fines` (V9), ставка в `ReaderCategory`, `BigDecimal`/`numeric(10,2)`, шестое правило выдачи (409), оплата библиотекарем, отчёт по месяцам SQL с `GROUP BY`; штрафы на «Мои книги», «Выдачи», «Отчёты» | `0203185` |
| 3. Журнал действий | Таблица `audit_log` (V10), `AuditService` с `Propagation.MANDATORY`, 7 действий, `GET /api/admin/audit` с фильтрами и пагинацией, страница `/admin/audit` | `bef3ad1` |
| 4. Качество | `-Xlint:all` + `failOnWarning`, исправлены все предупреждения; JaCoCo LINE ≥ 0,70 (факт 90,9 %); новые строки матрицы доступа | `05699de` |
| Демонстрация | Часовой пояс `Asia/Bishkek` в Compose; ошибки параметров по-русски с `requestId`; мелкие правки страниц | `3218949` |
| Критика | `@Version` у выдач, броней, штрафов (V11); блокировка читателя; очередь при правке книги; запрет удаления книги с бронями; фильтр `available`; срок закрепления; индексы отчёта | `f714132` |
| 5. Документация | `README.md`, этот гайд, `API_EXAMPLES.md`, `LAB10_ANSWERS.md`, `demo.sh` | `docs:` |
| 6. Демонстрация | Сценарий проверен на `docker compose up --build` с пустой БД (глава 9) | — |
| Регистрация в вебе | Страница `/register` со ссылкой со страницы входа; тот же `AuthService.registerReader`, что и API (глава 8.1) | `docs:`/`feat(web)` |

### 1.3. Технологии и версии (из собранного `library-1.0-SNAPSHOT.jar`)

| Компонент | Версия |
|---|---|
| Java | 21 (Microsoft Build of OpenJDK 21.0.12 локально; `eclipse-temurin:21` в Docker) |
| Spring Boot | 4.1.2 (Spring Framework 7.0.10, Spring Security 7.1.2) |
| Hibernate ORM | 7.4.13.Final |
| PostgreSQL | 17 (Docker), драйвер 42.7.14 |
| Flyway | 11.10.1 |
| Tomcat | 11.0.27 |
| springdoc-openapi | 3.1.1 |
| Thymeleaf | 3.1.5 (+ extras-springsecurity6) |
| HTMX | 2.0.11 (WebJar) |
| STOMP.js | 7.3.0 (WebJar) |
| Caffeine | 3.2.4 |
| Micrometer | 1.17.2 (+ Prometheus registry) |
| Testcontainers | 2.0.5 |
| JaCoCo | 0.8.12 |

### 1.4. Новые зависимости

**Нет.** Всё в ЛР 10 сделано на зависимостях ЛР 3–9. В `pom.xml` изменены только плагины:
`maven-compiler-plugin` (`-Xlint:all`, `failOnWarning`) и правило JaCoCo (`LINE ≥ 0.70`).

### 1.5. Что изменилось в REST-контрактах (было → стало)

| Место | Было (ЛР 9) | Стало (ЛР 10) |
|---|---|---|
| `POST /api/loans`, `/api/loans/batch` | 5 правил | + правило 6: неоплаченные штрафы → 409; правило 5 учитывает экземпляры, закреплённые за чужими бронями → 409 |
| `POST /api/loans/{id}/return` | только возврат | + штраф при просрочке, + закрепление за первым в очереди; одновременный повторный возврат → 409 |
| `PUT /api/books/{isbn}` | `copies ≥ на руках` | `copies ≥ на руках + закреплено`, новые экземпляры уходят очереди |
| `DELETE /api/books/{isbn}` | 409 при активных выдачах | + 409 при активных бронях |
| `GET /api/books/search?available=true` | `copies > на руках` | `copies > на руках + закреплено` (как `availableCopies`) |
| текст 409 «нет экземпляров» | `… книги Чистый код ` | `… книги «Чистый код»` |
| 400 на нет/неверный параметр | текст Spring на английском, без `requestId` | по-русски, с `requestId` |
| **новые** | — | `/api/me/reservations` (GET, POST, DELETE `{id}`), `/api/reservations` (GET), `/api/me/fines`, `/api/fines` (GET), `/api/fines/{id}/pay`, `/api/reports/fines`, `/api/admin/audit` |

### 1.6. Карта изменений

Полный список — `git diff --stat 5ffb300` (135 файлов). Главное:

| Файл | Что в нём и зачем |
|---|---|
| **БД** | |
| `db/migration/V8__reservations.sql` | таблица броней, частичный уникальный индекс «1 активная бронь на книгу» |
| `db/migration/V9__fines.sql` | таблица штрафов, `numeric(10,2)`, CHECK, индексы |
| `db/migration/V10__audit_log.sql` | журнал действий, CHECK на список действий, индексы фильтров |
| `db/migration/V11__optimistic_versions.sql` | столбец `version` у `loans`, `reservations`, `fines` |
| **entity** | |
| `Reservation`, `ReservationStatus` | бронь и её конечный автомат `WAITING → HELD → FULFILLED/EXPIRED`, `→ CANCELLED` |
| `Fine` | штраф; `forLateReturn`, `pay` (повторная оплата запрещена) |
| `AuditEntry`, `AuditAction` | запись журнала и 7 действий |
| `ReaderCategory` | + ставка штрафа за день и `fineFor(days)` |
| `Loan` | + `@Version` |
| `Isbn`, `ReaderCategory` (перенос) | из корня пакета в `entity` |
| **repository** | |
| `ReservationRepository`, `FineRepository`, `AuditRepository` | запросы очереди, штрафов, фильтр журнала (Criteria) |
| `ReaderRepository.findForUpdate` | блокировка читателя (лимит 3 броней) |
| `ReportRepository.finesByMonth` | SQL отчёта с `UNION ALL` + `GROUP BY` |
| `BookSpecifications.hasAvailableCopies` | + закреплённые экземпляры |
| **service** | |
| `ReservationService` | правила броней, очередь, закрепление, отмена, истечение |
| `ReservationExpiryJob` | ежедневный запуск `expireHolds` по cron |
| `ReservationHeldEvent`, `ReservationNotifier` | событие и отправка уведомления после фиксации |
| `FineService`, `UnpaidFinesException` | начисление, оплата, список; исключение правила 6 |
| `AuditService` | запись в журнал (MANDATORY) и поиск |
| `LibraryService` | правило 6, штраф и закрепление при возврате, журнал, учёт броней в `updateBook`/`removeBook` |
| `AuthService`, `AdminInitializer` | `USER_CREATED` в журнал |
| `ReportService` | отчёты для контроллеров (раньше контроллер ходил в репозиторий) + `finesReport` |
| `LibraryService`, `PersonService`, исключения, `BookCsvImporter`, `CsvBook` (перенос) | из корня пакета в `service` |
| **web** | |
| `MeController` | + `/api/me/reservations`, `/api/me/fines` |
| `ReservationController`, `FineController`, `AdminController` | очереди, штрафы, журнал |
| `ReservationRequest/Response`, `FineResponse`, `AuditResponse` | DTO |
| `CatalogPageController` | кнопка «Забронировать», очередь на карточке |
| `ReaderPageController` | штрафы и брони на «Мои книги», отмена брони |
| `LoansPageController` | неоплаченные штрафы, «Отметить оплату» |
| `ReportsPageController` | отчёт по штрафам |
| `AuditPageController` | страница журнала |
| `ApiExceptionHandler` | 409 для броней/штрафов, 400 параметров по-русски с `requestId` |
| **templates** | `books/view.html`, `me/loans.html`, `loans/list.html`, `reports/index.html`, `admin/audit.html`, `fragments/layout.html` (пункт «Журнал», подвал) |
| **config** | `AppProperties.Reservations` (`hold-days`, `expiry-cron`), `SecurityConfig` (правила новых путей) |
| **сборка** | `pom.xml` (lint, JaCoCo), `compose.yaml` (`name: library-lab10`, `TZ`), `.env.example` (`TZ`, `APP_RESERVATION_EXPIRY_CRON`) |
| **тесты** | новые: `ReservationServiceTest`, `ReservationIntegrationTest`, `FineServiceTest`, `FineIntegrationTest`, `AuditIntegrationTest`; дополнены `LibraryServiceTest`, `LastCopyRaceTest`, `SecurityMatrixTest`, `WebPagesIntegrationTest`, `RepositoryTest`, `AdminInitializerTest`; удалены `LibraryLab2Test`, `LibraryTest` (модель ЛР 1–2) |

---

## 2. Архитектура и ключевые решения

### 2.1. Слои и путь запроса

```
HTTP → RequestIdFilter (X-Request-Id, MDC)
     → SecurityFilterChain: API (/api/**, JWT, STATELESS) или веб (formLogin, сессия, CSRF)
     → контроллер web.* (@RestController / @Controller) → Bean Validation (@Valid)
     → сервис service.* (@PreAuthorize → @Transactional)
          → repository.* (Spring Data JPA, Criteria, JdbcClient) → PostgreSQL
          → AuditService.record (та же транзакция)
          → ApplicationEventPublisher (LoanEvent, ReservationHeldEvent)
     → COMMIT → @TransactionalEventListener(AFTER_COMMIT) → SimpMessagingTemplate (WebSocket)
     → ответ JSON / HTML; ошибка → ApiExceptionHandler → ProblemDetail (или страница error/*.html)
```

### 2.2. Решения и их причины

| Решение | Почему | Отвергнутые альтернативы |
|---|---|---|
| Бронь — отдельная сущность с конечным автоматом статусов | очередь, закрепление, история броней читателя на «Мои книги» | флаг на выдаче — нет очереди и истории |
| Закрепление считается «занятым» экземпляром: свободно = всего − на руках − `HELD` | одно правило для выдачи, брони, правки книги и фильтра каталога | отдельная таблица «зарезервированных экземпляров» — дублирование данных |
| Все изменения очереди под блокировкой строки книги (`SELECT … FOR UPDATE`) | та же блокировка, что у выдачи (ЛР 7): возврат+закрепление не смешиваются с параллельной выдачей | сериализуемый уровень изоляции — повторы транзакций по всему приложению |
| `@Version` у выдач, броней, штрафов (V11) | строка читается до блокировки книги; второй одновременный возврат/оплата получает 409, а не перезапись | блокировать каждую строку — больше запросов и риск взаимоблокировок |
| Уведомление — `AFTER_COMMIT`, в ту же личную очередь `/user/queue/notifications`, что и напоминания ЛР 8 | откат не порождает ложных уведомлений; на страницах уже есть подписка и всплывающее окно | отправка внутри транзакции |
| Штраф хранит копию ISBN и названия книги; `loan_id ON DELETE SET NULL` | штраф и отчёт переживают удаление книги/выдачи | FK на книгу — нельзя удалить книгу со штрафом |
| Журнал: `Propagation.MANDATORY`, без FK на объекты, `entity_id` — строка | запись только вместе с действием; запись `BOOK_DELETED` переживает удаление книги; один столбец для ISBN, id и имени пользователя | `REQUIRES_NEW` — запись сохранилась бы при откате действия (нарушает задание) |
| Самостоятельная регистрация пишется от имени нового пользователя (`recordAs`) | в момент регистрации никто не вошёл; «system» вводил бы в заблуждение | `anonymousUser` |
| Часовой пояс приложения в Docker — `TZ=Asia/Bishkek` | «сегодня» для выдач, сроков и штрафов — местная дата | UTC контейнера: ночью выдачи получали вчерашнюю дату (обнаружено на демонстрации) |

### 2.3. Отклонения от методички

- **Номера миграций.** Методичка не задаёт номера; из-за сдвига ЛР 5 (`V4__book_version`) новые миграции — V8–V11.
- **Срок закрепления «3 дня»** трактуется как день возврата и ещё два дня включительно (`heldUntil = сегодня + holdDays − 1`), снятие — в ночь на четвёртый день (критика указала, что `сегодня + 3` давало фактически 4 дня).
- **Удаление книги с активными бронями** запрещено (409) — методичка этот случай не описывает; так брони не исчезают у читателя молча.

---

## 3. Задание 1. Бронирование книг

### 3.1. Требование своими словами

Если свободных экземпляров нет, читатель бронирует книгу (API и кнопка на карточке). Не более одной
активной брони на книгу и трёх всего. Брони — очередь по времени создания. При возврате экземпляр
закрепляется за первым в очереди на 3 дня, выдать его другому нельзя; читатель получает уведомление по
WebSocket. Ежедневная задача снимает истёкшие закрепления и передаёт книгу следующему. Читатель
отменяет бронь, библиотекарь видит очереди. Модульные тесты правил + интеграционный «возврат —
закрепление — выдача».

### 3.2. Файлы

- `src/main/resources/db/migration/V8__reservations.sql`
- `src/main/java/kg/course/library/entity/Reservation.java`, `ReservationStatus.java`
- `src/main/java/kg/course/library/repository/ReservationRepository.java`, `ReaderRepository.java` (`findForUpdate`)
- `src/main/java/kg/course/library/service/ReservationService.java`, `ReservationExpiryJob.java`, `ReservationHeldEvent.java`, `ReservationNotifier.java`, `ReservationException.java`
- `src/main/java/kg/course/library/service/LibraryService.java` (правило 5, `returnBook`, `updateBook`, `removeBook`)
- `src/main/java/kg/course/library/web/MeController.java`, `ReservationController.java`, `ReservationRequest.java`, `ReservationResponse.java`, `CatalogPageController.java`, `ReaderPageController.java`
- `src/main/resources/templates/books/view.html`, `me/loans.html`
- `src/main/java/kg/course/library/config/AppProperties.java` (`Reservations`), `SecurityConfig.java`

### 3.3. Модель: конечный автомат брони

```
            reserve()                 assignFreeCopies()            выдача держателю
  (нет) ───────────────▶ WAITING ─────────────────────▶ HELD ───────────────────▶ FULFILLED
                           │  ▲                           │ heldUntil < today (01:00)
                           │  └── (место в очереди)       ▼
                           │                           EXPIRED  → экземпляр следующему
                           └── cancel() ──▶ CANCELLED ◀── cancel() (экземпляр следующему)
```

`Reservation` проверяет переходы сам: `hold` только из `WAITING`, `expire` только из `HELD`, `fulfill`
и `cancel` только из активных (`WAITING`, `HELD`), иначе `IllegalStateException` (→ 409). Тест
`ReservationServiceTest.reservationStateMachine_rejectsIllegalTransitions`.

### 3.4. Ключевой код `ReservationService`

**Бронь (`reserve`):**

```java
@PreAuthorize("hasRole('READER')")                 // только читатель; номер билета — из токена/сессии
@Transactional
public Reservation reserve(String cardNumber, Isbn isbn) {
    Book book = lockBook(isbn);                     // SELECT … FROM books … FOR UPDATE; нет книги → 404
    Reader reader = readers.findForUpdate(cardNumber)   // SELECT … FROM readers … FOR UPDATE: параллельные
            .orElseThrow(...);                           // брони одного читателя идут по очереди → лимит 3 не обходится
    if (loans.existsByReaderCardNumberAndBookIsbnAndReturnedOnIsNull(cardNumber, isbn))   // книга у него на руках
        throw new ReservationException("Книга «…» уже у вас на руках");                   // → 409
    if (reservations.findFirstByBookIsbnAndReaderCardNumberAndStatusIn(isbn, cardNumber, ACTIVE).isPresent())
        throw new ReservationException("У вас уже есть активная бронь на книгу «…»");     // правило «1 на книгу»
    if (reservations.countByReaderCardNumberAndStatusIn(cardNumber, ACTIVE) >= MAX_ACTIVE) // MAX_ACTIVE = 3
        throw new ReservationException("Нельзя иметь больше 3 активных броней");
    if (freeCopies(book) > 0)                                                             // бронь только при нехватке
        throw new ReservationException("У книги «…» есть свободные экземпляры — бронь не нужна…");
    return reservations.save(new Reservation(book, reader, Instant.now(clock)));          // статус WAITING
}
```

Правило «1 активная бронь на книгу» продублировано в БД частичным уникальным индексом
`ux_reservations_active_reader_book … WHERE status IN ('WAITING','HELD')`.

**Свободные экземпляры:**

```java
public long freeCopies(Book book) {
    return book.getCopies()
            - loans.countByBookIsbnAndReturnedOnIsNull(book.getIsbn())                 // на руках
            - reservations.countByBookIsbnAndStatus(book.getIsbn(), ReservationStatus.HELD); // закреплено
}
```

Используется в брони, в `LibraryService.availableCopies` (поле `availableCopies` ответов книг) и
повторяется в `BookSpecifications.hasAvailableCopies` (фильтр `available=true`) двумя подзапросами:
`copies > count(loans без возврата) + count(reservations HELD)`.

**Закрепление (`assignFreeCopies`)** — вызывается в транзакции, которая уже держит блокировку книги:
возврат, отмена закреплённой брони, снятие истёкших, правка числа экземпляров.

```java
long free = freeCopies(book);
while (free > 0) {
    var next = reservations.findFirstByBookIsbnAndStatusOrderByCreatedAtAscIdAsc(isbn, WAITING); // голова очереди
    if (next.isEmpty()) break;
    Reservation r = next.get();
    r.hold(today.plusDays(holdDays - 1L));          // «на 3 дня»: сегодня, завтра, послезавтра включительно
    reservations.saveAndFlush(r);
    events.publishEvent(new ReservationHeldEvent(r.getId(), isbn, title, card, r.getHeldUntil()));
    free--;
}
```

Очередь — `ORDER BY created_at, id` (id разрешает равенство времени). Место в очереди —
`countAhead(...) + 1` (сколько `WAITING` той же книги создано раньше).

**Правило выдачи 5 (в `LibraryService.issueValidated`):**

```java
long onLoan = loanRepository.countByBookIsbnAndReturnedOnIsNull(book.getIsbn());
long heldForOthers = reservations.heldForOthers(book.getIsbn(), cardNumber); // HELD не этого читателя
if (onLoan + heldForOthers >= book.getCopies()) → BookUnavailableException (409)
    // «Свободные экземпляры книги «…» закреплены за читателями из очереди броней»
...
reservations.fulfill(book.getIsbn(), cardNumber);  // своя активная бронь → FULFILLED
```

Держателю закрепления выдача проходит: его `HELD` не входит в `heldForOthers`.

**Возврат (`LibraryService.returnBook`):** блокировка книги → `saveAndFlush(loan.markReturned(date))`
(флаш сразу — конфликт версии при двойном возврате всплывает до вставки штрафа) → штраф (задание 2) →
`reservations.assignFreeCopies(book, date)` → журнал → событие `LoanEvent`.

**Снятие истёкших (`expireHolds`)** — `ReservationExpiryJob`, cron `app.reservations.expiry-cron`
(по умолчанию `0 0 1 * * *`, 01:00):

```java
List<Reservation> expired = reservations.findByStatusAndHeldUntilBeforeOrderByIdAsc(HELD, today); // heldUntil < today
for (Reservation r : expired) {
    Book book = lockBook(r.getBook().getIsbn());
    r.expire();                       // HELD → EXPIRED
    reservations.saveAndFlush(r);
    assignFreeCopies(book, today);    // экземпляр — следующему (с уведомлением)
}
```

**Отмена (`cancel`)** — только своя бронь (чужая или несуществующая — 404, чтобы не раскрывать чужие
брони); неактивная — 409; отмена закреплённой сразу передаёт экземпляр следующему.

**Правка и удаление книги** (после критики): `updateBook` запрещает `copies < на руках + закреплено`
и вызывает `assignFreeCopies(saved)` — добавленные экземпляры сразу закрепляются за ожидающими, а не
достаются первому пришедшему без брони; `removeBook` при активных бронях — 409.

### 3.5. Уведомление (WebSocket)

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)   // только после COMMIT
public void onHeld(ReservationHeldEvent event) {
    var user = users.findByReaderCardNumber(event.cardNumber());       // учётная запись по номеру билета
    if (user.isEmpty()) return;                                        // читатель без учётки — только в очереди у библиотекаря
    messaging.convertAndSendToUser(user.get().getUsername(), "/queue/notifications",
            new Notification("Книга «…» закреплена за вами до 2026-12-10 включительно — заберите её в библиотеке",
                             isbn, heldUntil));
}
```

Spring отправляет сообщение в `/user/{username}/queue/notifications`; только сессии этого пользователя
подписаны на `/user/queue/notifications` (личная очередь из доп. задания ЛР 8). Скрипт `layout.html`
показывает всплывающее окно на любой странице читателя. Проверено в браузере:
[`img/ws-hold-notification.jpg`](img/ws-hold-notification.jpg).

### 3.6. API

| Метод и путь | Роль | Успех | Ошибки |
|---|---|---|---|
| `POST /api/me/reservations` `{"isbn"}` | READER | 201 | 400, 404, 409 |
| `GET /api/me/reservations` | READER | 200 | 401, 403 |
| `DELETE /api/me/reservations/{id}` | READER | 200 (`CANCELLED`) | 404, 409 |
| `GET /api/reservations?isbn=` | LIBRARIAN, ADMIN | 200 (очередь книги) | 404 |
| `GET /api/reservations` | LIBRARIAN, ADMIN | 200 (все очереди) | — |

Поля ответа: `id, isbn, title, cardNumber, readerName, status, createdAt, heldUntil, position`.
Полные ответы — `API_EXAMPLES.md`, раздел 22.

### 3.7. Веб

- **Карточка `/books/{isbn}`:** у читателя при `availableCopies == 0` — кнопка «Забронировать»
  (`POST /books/{isbn}/reserve`, PRG, flash «Книга забронирована, ваше место в очереди: N» или текст
  ошибки); у библиотекаря и админа — таблица «Очередь броней».
- **«Мои книги» `/me/loans`:** таблица «Мои брони» (создана, состояние: «в очереди, место N» /
  «закреплена до …» / «выдана» / «отменена» / «закрепление истекло»), кнопка «Отменить»
  (`POST /me/reservations/{id}/cancel`).

### 3.8. Что происходит «под капотом» при возврате книги с очередью

1. `SELECT … FROM loans WHERE id=?` (выдача), `SELECT … FROM books WHERE isbn=? FOR UPDATE`.
2. `UPDATE loans SET returned_on=?, version=version+1 WHERE id=? AND version=?` (0 строк → 409).
3. При просрочке `INSERT INTO fines …`.
4. `SELECT count(*) …` на руках и `HELD`; `SELECT … FROM reservations WHERE book_isbn=? AND status='WAITING' ORDER BY created_at, id LIMIT 1`;
   `UPDATE reservations SET status='HELD', held_until=?, version=… WHERE id=? AND version=?`.
5. `INSERT INTO audit_log …` (`LOAN_RETURNED`).
6. `COMMIT` → `ReservationNotifier` → STOMP-сообщение; `LoanEventNotifier` → `/topic/loans`.

### 3.9. Проверка

- Руками: глава 9, шаг 3; `API_EXAMPLES.md` раздел 22.
- Тесты: `ReservationServiceTest` (16 модульных), `ReservationIntegrationTest` (3 интеграционных:
  возврат → закрепление + уведомление только держателю → отказ другому → выдача держателю; истечение →
  следующему, отмена освобождает место; роли и 409 при свободных экземплярах; фильтр `available` и
  запрет удаления книги с бронями), строки `SecurityMatrixTest`.

---

## 4. Задание 2. Штрафы за просрочку

### 4.1. Требование своими словами

При возврате с просрочкой начисляется штраф; ставка за день — в `ReaderCategory`; сумма —
`numeric(10,2)` / `BigDecimal`. Шестое правило выдачи: неоплаченные штрафы → 409. Библиотекарь
отмечает оплату `POST /api/fines/{id}/pay`; читатель видит штрафы на «Мои книги». Отчёт
`GET /api/reports/fines?year=` — начислено и оплачено по месяцам SQL-запросом с группировкой.

### 4.2. Файлы

`V9__fines.sql`; `entity/Fine.java`, `entity/ReaderCategory.java`; `repository/FineRepository.java`,
`repository/ReportRepository.java`; `service/FineService.java`, `service/UnpaidFinesException.java`,
`service/LibraryService.java`, `service/ReportService.java`, `service/LoanMetrics.java`;
`web/FineController.java`, `web/FineResponse.java`, `web/MeController.java`, `web/ReportController.java`,
`web/LoansPageController.java`, `web/ReaderPageController.java`, `web/ReportsPageController.java`,
`web/ApiExceptionHandler.java`; шаблоны `me/loans.html`, `loans/list.html`, `reports/index.html`.

### 4.3. Ставки — `ReaderCategory`

```java
STUDENT(14, 3, "5.00"),     // срок 14 дней, лимит 3 книги, 5,00 сом за день просрочки
TEACHER(30, 10, "3.00"),
GUEST(7, 1, "10.00");

ReaderCategory(int loanDays, int maxBooks, String finePerDay) {
    this.finePerDay = new BigDecimal(finePerDay);   // из строки: new BigDecimal(5.1) дал бы 5.0999999…
}

public BigDecimal fineFor(long daysOverdue) {
    if (daysOverdue <= 0) throw new IllegalArgumentException(...);
    return finePerDay.multiply(BigDecimal.valueOf(daysOverdue)).setScale(2, RoundingMode.HALF_UP);
}
```

### 4.4. Сущность `Fine`

- `amount` — `@Column(precision = 10, scale = 2) BigDecimal` ↔ `NUMERIC(10,2)`.
- `Fine.forLateReturn(loan, returnedOn)`: дни = `ChronoUnit.DAYS.between(dueOn, returnedOn)`; копирует ISBN
  и название книги (штраф переживает удаление книги), `accruedOn = returnedOn`.
- `pay(date)`: уже оплачен → `IllegalStateException` (→ 409 «Штраф №1 уже оплачен 2026-12-07»); дата
  раньше начисления → `IllegalArgumentException` (→ 400).
- `@Version` (V11): две одновременные оплаты — вторая получает 409, в журнале одна запись `FINE_PAID`.

### 4.5. `FineService`

```java
@Transactional                                    // вызывается из транзакции возврата (REQUIRED — присоединяется)
public Optional<Fine> accrueIfLate(Loan loan, LocalDate returnedOn) {
    if (!returnedOn.isAfter(loan.getDueOn())) return Optional.empty();   // в срок или раньше — штрафа нет
    return Optional.of(fines.save(Fine.forLateReturn(loan, returnedOn)));
}

public boolean hasUnpaid(String cardNumber)       // EXISTS … WHERE card_number=? AND paid_on IS NULL
                                                  // (частичный индекс idx_fines_unpaid)

@PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")  // оплату отмечает только персонал
@Transactional
public Fine pay(long id, LocalDate date) {
    Fine fine = fines.findWithReaderById(id).orElseThrow(() -> new NotFoundException("Штраф №" + id + " не найден"));
    fine.pay(date);
    Fine saved = fines.save(fine);
    audit.record(AuditAction.FINE_PAID, "FINE", id, "Оплачен штраф 55.00 сом, читатель …, книга «…»");
    return saved;
}
```

### 4.6. Шестое правило выдачи

В `LibraryService.issueValidated` сразу после правила 3 (просрочки) — оба правила о долгах читателя:

```java
if (fines.hasUnpaid(cardNumber)) {
    metrics.rejected("unpaid_fines");                 // library.loans.rejected{reason="unpaid_fines"}
    throw new UnpaidFinesException("У читателя " + cardNumber
            + " есть неоплаченные штрафы — выдача невозможна до оплаты");   // → 409 в ApiExceptionHandler
}
```

Порядок правил: читатель (404) → книга (404) → просрочки (409) → **штрафы (409)** → лимит (409) →
свободные экземпляры с учётом броней (409).

### 4.7. Отчёт по месяцам — SQL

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

- Начисление относится к месяцу `accrued_on`, оплата — к месяцу `paid_on` (декабрьский штраф,
  оплаченный в январе, попадает в оба года).
- `:year` — параметр `JdbcClient` (SQL-инъекция невозможна).
- Условие — диапазон дат, поэтому работают индексы `idx_fines_accrued_on`, `idx_fines_paid_on`
  (с `EXTRACT(YEAR …) = :year` индексы не использовались — замечание критики).
- `ReportService.finesReport` дополняет месяцы без штрафов нулями (всегда 12 строк) и считает итоги;
  год вне 2000–2100 → 400.

### 4.8. API и веб

| Метод и путь | Роль | Успех | Ошибки |
|---|---|---|---|
| `GET /api/me/fines` | READER | 200 | 401, 403 |
| `GET /api/fines?cardNumber=&unpaid=` | LIBRARIAN, ADMIN | 200 | 401, 403 |
| `POST /api/fines/{id}/pay` | LIBRARIAN, ADMIN | 200 | 403, 404, 409 |
| `GET /api/reports/fines?year=` | LIBRARIAN, ADMIN | 200 | 400 |

Ответ штрафа: `id, loanId, cardNumber, isbn, title, daysOverdue, amount, accruedOn, paidOn, paid`.

Веб: «Мои книги» — таблица «Мои штрафы» и строка «К оплате: 55.00 сом. Пока штраф не оплачен, новые
книги не выдаются»; «Выдачи» — таблица «Неоплаченные штрафы» с кнопкой «Отметить оплату»
(`hx-post="/loans/fines/{id}/pay"`, `hx-confirm`, обновляется блок таблиц); «Отчёты» — «Штрафы за ГГГГ
год» с выбором года.

### 4.9. Проверка

Глава 9, шаг 4; `API_EXAMPLES.md` раздел 23. Тесты: `FineServiceTest` (12: ставки 4 категорий
параметризованно, `fineFor(0)`, начисление/нет, оплата, 404, повторная, дата раньше начисления,
фильтры списка), `LibraryServiceTest.issueBook_unpaidFines_…`, `FineIntegrationTest` (сценарий
«возврат с просрочкой → 120.00 → 409 → 403 читателю → оплата → повторная 409 → 404 → выдача → отчёт
по месяцам → 400 на год 1999», возврат в срок без штрафа), `WebPagesIntegrationTest.fines_readerSeesDebt_librarianMarksPaid`.

---

## 5. Задание 3. Журнал действий

### 5.1. Требование

Таблица `audit_log`: время, пользователь, действие (7 значений), тип и id объекта, описание. Запись в
той же транзакции, что и действие: отменили действие — записи нет. `GET /api/admin/audit` и страница
администратора с фильтрами по пользователю, действию, периоду и пагинацией.

### 5.2. Файлы

`V10__audit_log.sql`; `entity/AuditEntry.java`, `entity/AuditAction.java`; `repository/AuditRepository.java`;
`service/AuditService.java`; вызовы в `LibraryService`, `FineService`, `AuthService`, `AdminInitializer`;
`web/AdminController.java`, `web/AuditResponse.java`, `web/AuditPageController.java`;
`templates/admin/audit.html`, `fragments/layout.html`; `config/SecurityConfig.java` (`/admin/**` → ADMIN).

### 5.3. `AuditService`

```java
@Transactional(propagation = Propagation.MANDATORY)   // нет транзакции → IllegalTransactionStateException
public void record(AuditAction action, String entityType, Object entityId, String description) {
    recordAs(currentUser(), action, entityType, entityId, description);
}

static String currentUser() {                          // имя из SecurityContext; аноним или нет входа → "system"
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null || auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated()
            ? SYSTEM : auth.getName();
}
```

**Почему `MANDATORY`, а не `REQUIRED` или `REQUIRES_NEW`:** `REQUIRES_NEW` открыл бы отдельную
транзакцию — запись сохранилась бы, даже если действие откатилось (прямое нарушение задания).
`REQUIRED` молча создал бы свою транзакцию при вызове вне транзакции. `MANDATORY` гарантирует: запись
пишется только внутри транзакции действия.

### 5.4. Где пишется

| Действие | Где | Объект | Пользователь |
|---|---|---|---|
| `BOOK_CREATED` | `LibraryService.addBook` (API, форма, импорт CSV) | `BOOK`, ISBN | вошедший |
| `BOOK_UPDATED` | `LibraryService.updateBook` | `BOOK`, ISBN | вошедший |
| `BOOK_DELETED` | `LibraryService.removeBook` | `BOOK`, ISBN | вошедший |
| `LOAN_ISSUED` | `LibraryService.issueValidated` (обычная и пакетная выдача) | `LOAN`, id | вошедший |
| `LOAN_RETURNED` | `LibraryService.returnBook` (+ сумма штрафа в описании) | `LOAN`, id | вошедший |
| `FINE_PAID` | `FineService.pay` | `FINE`, id | вошедший |
| `USER_CREATED` | `AuthService.registerReader` | `USER`, имя | **сам новый пользователь** (`recordAs`) |
| `USER_CREATED` | `AuthService.createLibrarian` | `USER`, имя | администратор |
| `USER_CREATED` | `AdminInitializer.run` (старт) | `USER`, имя | `system` |

### 5.5. Поиск

`AuditRepository.filter(username, action, from, to)` — Criteria API, каждый фильтр только если задан;
`AuditService.search` переводит даты `from`/`to` (включительно) в `Instant` по часовому поясу `Clock`:
`[from 00:00; to+1 00:00)`; `from > to` → 400. `@PreAuthorize("hasRole('ADMIN')")` — вторая линия
защиты помимо URL-правила. Сортировка — `createdAt DESC, id DESC`.

API: `GET /api/admin/audit?username=&action=&from=&to=&page=0&size=20` → `PageResponse<AuditResponse>`
(`size` 1–100, иначе 400). Страница `/admin/audit`: форма фильтров, таблица (время в формате
`yyyy-MM-dd HH:mm:ss`), пагинация по 20 с сохранением фильтров; пункт меню «Журнал» виден только ADMIN.

### 5.6. Проверка

`AuditIntegrationTest.actionsAreRecorded_withActor_andRollbackLeavesNoEntry`:
1. первая запись `USER_CREATED` — от `system` (админ при старте);
2. `POST /api/books` → `BOOK_CREATED` от `audit-lib`;
3. выдача → `LOAN_ISSUED` = 1;
4. **пакетная выдача, вторая книга 409 → транзакция откатывается → `LOAN_ISSUED` по-прежнему 1**;
5. возврат и удаление → `LOAN_RETURNED`, `BOOK_DELETED`;
6. регистрация → `USER_CREATED` от `audit-reader`;
7. фильтры API, пустой период, `from > to` → 400, `size=500` → 400, библиотекарь → 403;
8. 400 на `action=UNKNOWN` и отсутствующий `year` — по-русски с `requestId`;
9. страница: админ видит «Удалена книга «Effective Java»», библиотекарь — 403.

Плюс `AdminInitializerTest`, `FineServiceTest` (проверка вызова `audit.record`),
`LastCopyRaceTest.twoConcurrentReturnsOfSameLoan_oneFineOneAuditEntry`.

---

## 6. Задание 4. Качество кода

| Требование | Как выполнено | Проверка |
|---|---|---|
| `mvnw verify` зелёный, строки ≥ 70 % | Maven Wrapper (с ЛР 9); JaCoCo `check`: LINE ≥ 0,70, INSTRUCTION ≥ 0,60, BRANCH ≥ 0,60 | `./mvnw clean verify` → 381 тест, LINE 90,9 % |
| Без предупреждений компилятора | `maven-compiler-plugin`: `-Xlint:all`, `showWarnings`, `failOnWarning` | любое предупреждение ломает сборку |
| Пакеты по слоям | только `entity`, `repository`, `service`, `web`, `config` (+ `LibraryApplication` в корне) | `ls src/main/java/kg/course/library` |
| Контроллеры без репозиториев | `ReportService` между `ReportController`/`ReportsPageController` и `ReportRepository` | ни один контроллер не вызывает `*Repository` (импортируется только record `BookStat` — тип результата отчёта) |
| Ошибки — ProblemDetail | `ApiExceptionHandler`: новые исключения → 409, 400 параметров по-русски, `requestId` во всех ответах, включая ответы базового класса | `SecurityMatrixTest`, `AuditIntegrationTest`, `FineIntegrationTest` |

**Исправленные предупреждения `-Xlint:all`:**
- `serial` — 12 исключений без `serialVersionUID` → добавлен `private static final long serialVersionUID = 1L`;
  в `InvalidSortException` поле `List` помечено `transient` (исключение не сериализуется, `List` не `Serializable`);
- `unchecked` в тестах — `any(Specification.class)` → `ArgumentMatchers.<Specification<Book>>any()`,
  `ArgumentCaptor.forClass(Specification.class)` → `ArgumentCaptor.captor()`,
  `thenReturn(a, b)` с generic varargs → `thenReturn(a).thenReturn(b)`.

**Таблица «исключение → код» (ЛР 3 + ЛР 10):**

| Исключение | Код |
|---|---|
| `MethodArgumentNotValidException` (валидация тела) | 400 + `errors` |
| `IllegalArgumentException`, `InvalidSortException`, нет/неверный параметр | 400 |
| `AuthenticationException` | 401 |
| `AccessDeniedException` | 403 |
| `NotFoundException` | 404 |
| `BookUnavailableException`, `LimitExceededException`, `OverdueException`, **`ReservationException`, `UnpaidFinesException`**, `IllegalStateException`, `ObjectOptimisticLockingFailureException`, `DataIntegrityViolationException` | 409 |
| `MaxUploadSizeExceededException` | 413 |
| `UnsupportedFileTypeException` | 415 |
| `ExternalServiceException` | 502 |
| `ExternalServiceTimeoutException` | 504 |
| прочее | 500 (без подробностей) |

---

## 7. Задание 5. Документация

`library/README.md` переписан под ЛР 10 по 22 разделам п. 4.4 `AGENT.md`; пункты задания 5 методички:

| Пункт методички | Раздел README |
|---|---|
| Назначение и перечень функций | «О проекте», «Все возможности системы» |
| Технологии и версии | «Технологии и версии» |
| Схема слоёв и схема БД | «Архитектура», «База данных» (mermaid `erDiagram`) |
| Запуск `docker compose up` и переменные окружения | «Запуск с нуля», «Переменные окружения» |
| Демо-учётки (кроме пароля админа) и примеры запросов | «Роли и права доступа», «API» |
| Роли и права | «Роли и права доступа» |

Остальное: этот гайд, [`API_EXAMPLES.md`](API_EXAMPLES.md), [`LAB10_ANSWERS.md`](LAB10_ANSWERS.md), [`demo.sh`](demo.sh).

---

## 8. Исправления по итогам критики и демонстрации

Критика (независимый ревьюер Opus по `git diff 5ffb300`): 0 критичных, 4 пробела, 2 противоречия,
2 недоопределённости, 2 предложения.

| Замечание | Решение |
|---|---|
| `updateBook` не знает об очереди: новые экземпляры доставались первому без брони; уменьшение не учитывало `HELD` | проверка `copies ≥ на руках + закреплено`; `assignFreeCopies` после сохранения; тесты `updateBook_copiesBelowLoansPlusHeld_throws`, `updateBook_morecopies_assignsToQueue` |
| Сущность читается до блокировки книги → двойной возврат давал два `LOAN_RETURNED`, отмена могла перезаписать `FULFILLED`, двойная оплата — два `FINE_PAID` | `@Version` у `Loan`, `Reservation`, `Fine` (V11), `saveAndFlush` при возврате; тест `LastCopyRaceTest.twoConcurrentReturnsOfSameLoan_oneFineOneAuditEntry` (5 раундов) |
| Лимит 3 броней обходится параллельными запросами на разные книги | `ReaderRepository.findForUpdate` в `reserve` |
| Фильтр `available=true` и `availableCopies` считали по-разному | подзапрос `HELD` в `BookSpecifications` |
| «3 дня» фактически были 4 | `heldUntil = сегодня + holdDays − 1` |
| Удаление книги молча удаляло брони (`ON DELETE CASCADE`) | 409 «есть активные брони» |
| Отчёт штрафов не использовал индексы | диапазон `MAKE_DATE` вместо `EXTRACT(YEAR …)` |
| Документация не готова, `LAB10_ANSWERS` п. 1 и 3 неточны | исправлено, написаны README и гайд |
| `demo.sh` не показывает уведомление; даты по UTC БД | пауза с подсказкой открыть «Мои книги» под bob; даты считаются в bash |
| `expireHolds` — одна транзакция на все книги | **не исправлено** — глава 14 |

Демонстрация выявила: даты выдач по UTC контейнера (ночью — вчерашние) → `TZ=Asia/Bishkek`; 400 на
отсутствующий параметр на английском и без `requestId` → свои обработчики; «Open Library недоступен:
null» → имя причины; сырое время броней на страницах → `#temporals.format`; подвал «ЛР № 8».

### 8.1. Регистрация читателя через веб (по просьбе пользователя)

До этого на странице входа была только подсказка «регистрируйтесь через `POST /api/auth/register`». Теперь
регистрация доступна и в браузере.

- **Файлы:**
  - `web/RegisterPageController.java` — `GET` и `POST /register`;
  - `web/RegisterForm.java` — JavaBean с теми же ограничениями, что у `RegisterRequest`, плюс `confirmPassword`;
  - `templates/register.html`;
  - ссылки в `login.html` и `fragments/layout.html`;
  - правило `/register` → `permitAll` в веб-цепочке `SecurityConfig`;
  - стиль `select` в `app.css`.
- **Логика:**
  1. `@Valid` проверяет поля.
  2. Пароли должны совпадать, иначе ошибка «Пароли не совпадают» под полем.
  3. `AuthService.registerReader` в одной транзакции создаёт читателя с автономером билета и учётную запись `READER` (BCrypt) и пишет `USER_CREATED` в журнал от имени нового пользователя.
  4. Занятое имя (`IllegalStateException`) — ошибка под полем «Имя пользователя». Гонка двух регистраций (`DataIntegrityViolationException`) — общая ошибка формы.
  5. После успеха — PRG: `redirect:/login` с flash-сообщением «Регистрация прошла: читательский билет R-… Войдите под именем …», имя подставлено в форму входа.
- **Безопасность:**
  - CSRF включён (скрытое поле `_csrf` от `th:action`);
  - пароль после ошибки в форму не возвращается;
  - вошедший пользователь со страницы `/register` перенаправляется на `/books`;
  - регистрировать можно только читателя, библиотекаря по-прежнему создаёт администратор.
- **Тесты (`WebPagesIntegrationTest`):**
  - ссылка на странице входа и форма для анонима, редирект для вошедшего;
  - успешная регистрация: категория, BCrypt, запись в журнале, flash;
  - ошибки полей и несовпадение паролей — учётка не создаётся;
  - занятое имя и отказ без CSRF (403).
- **Проверено в браузере:** скриншоты `img/screens/12-register.png`, `13-register-errors.png`, `14-register-success.png`; после входа «Мои книги» показывает выданный билет.

---

## 9. Задание 6. Сценарий демонстрации

Время: 5–10 минут. Все команды — из каталога `library/`. Ответы, снятые в реальном прогоне, —
`API_EXAMPLES.md` разделы 22–25.

| # | Шаг | Команда / действие | Ожидаемый результат |
|---|---|---|---|
| 0 | Пустая БД, сборка | `cp .env.example .env` (заполнить секреты), `docker compose up --build -d` | `docker compose ps`: `db` и `app` — `healthy` (≈ 40 с) |
| 0 | Готовность | `docker compose exec -T app wget -qO- http://localhost:9091/actuator/health/readiness` | `{"status":"UP"}` |
| 1 | Весь REST-сценарий | `bash docs/lab10/demo.sh` | шаги 1–5 ниже с кодами 201/409/200/403… |
| 1 | Регистрация читателей | `POST /api/auth/register` ×2 | 201, `cardNumber` R-00004, R-00005 |
| 1 | Вход админа, создание и вход библиотекаря | `POST /api/auth/login`, `POST /api/admin/librarians` | токены, 201 |
| 2 | Книга с обложкой | `POST /api/books` (1 экз.), `PUT …/cover` | 201, 204; `GET …/cover` → 200 `image/png` |
| 2 | Данные Open Library | `GET /api/books/9780134685991/details` | 200 с `publisher`, `pages`… (при недоступности сети — 502 ProblemDetail) |
| 3 | Выдача | `POST /api/loans` (alice) | 201 |
| 3 | Нет экземпляров | `POST /api/loans` (bob) | 409 «Нет свободных экземпляров книги «Effective Java»» |
| 3 | Бронь | `POST /api/me/reservations` (bob) | 201, `WAITING`, `position: 1` |
| 3 | Уведомление | **браузер:** `http://localhost:8090/login` → bob → «Мои книги»; в терминале Enter | — |
| 3 | Возврат и закрепление | `POST /api/loans/{id}/return` | 200; у bob всплывает «Книга «Effective Java» закреплена за вами до … включительно»; `GET /api/me/reservations` → `HELD` |
| 3 | Закреплённую другому нельзя | `POST /api/loans` (alice) | 409 «…закреплены за читателями из очереди броней» |
| 3 | Выдача держателю | `POST /api/loans` (bob) | 201, бронь `FULFILLED` |
| 4 | Возврат с просрочкой | выдача в прошлом (psql), `POST …/return` | 200; `GET /api/me/fines` → `daysOverdue: 11`, `amount: 55.00` |
| 4 | Отказ в выдаче | `POST /api/loans` (alice) | 409 «есть неоплаченные штрафы» |
| 4 | Оплата | `POST /api/fines/{id}/pay` читателем / библиотекарем | 403 / 200 `paid: true` |
| 4 | Выдача после оплаты | `POST /api/loans` (alice) | 201 |
| 5 | Отчёты | `GET /api/reports/fines?year=2026`, `/api/reports/top?n=3` | 12 месяцев, декабрь 55.00 / 55.00 |
| 5 | Журнал | `GET /api/admin/audit?size=5`, `?action=FINE_PAID`; браузер `/admin/audit` (админ) | записи с пользователями; библиотекарю 403 |
| 5 | Метрики | `…/actuator/metrics/library.loans.rejected?tag=reason:unpaid_fines` | `COUNT 1.0` |
| 5 | Состояние | `…/actuator/health` (ADMIN), `…/actuator/info` | детали компонентов; версия и время сборки |
| 5 | Grafana (по желанию) | `http://localhost:${GRAFANA_PORT}` | дашборд «Библиотека» (ЛР 9) |

**Проверено 2026-12-08** на этой машине (проект Compose `library-lab10-demo`, порт 8090): все шаги
дали ожидаемые коды, кроме Open Library — локальный DNS отвечал SERVFAIL на `openlibrary.org`
(через DNS-over-HTTPS сайт доступен), поэтому `details` → 502 и `health` администратора → 503
(компонент `openLibrary` DOWN; готовность при этом UP). Уведомление в браузере пришло в реальном
времени — скриншот `img/ws-hold-notification.jpg`.

---

## 10. Миграции БД и схема после ЛР 10

Применённые миграции: V1 init, V2 seed, V3 add, V4 book_version, V5 rename_users_to_persons,
V6 auth_users, V7 refresh_tokens, **V8 reservations, V9 fines, V10 audit_log, V11 optimistic_versions**.
Следующий свободный номер — **V12**.

### V8__reservations.sql

```sql
CREATE TABLE reservations (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    book_isbn   VARCHAR(13) NOT NULL REFERENCES books (isbn) ON DELETE CASCADE,
    card_number VARCHAR(7)  NOT NULL REFERENCES readers (card_number),
    created_at  TIMESTAMPTZ NOT NULL,
    status      VARCHAR(16) NOT NULL
        CHECK (status IN ('WAITING', 'HELD', 'FULFILLED', 'CANCELLED', 'EXPIRED')),
    held_until  DATE,
    CHECK (status <> 'HELD' OR held_until IS NOT NULL)
);
CREATE UNIQUE INDEX ux_reservations_active_reader_book
    ON reservations (book_isbn, card_number) WHERE status IN ('WAITING', 'HELD');
CREATE INDEX idx_reservations_queue ON reservations (book_isbn, status, created_at, id);
CREATE INDEX idx_reservations_reader ON reservations (card_number, status);
CREATE INDEX idx_reservations_held_until ON reservations (held_until) WHERE status = 'HELD';
```

### V9__fines.sql

```sql
CREATE TABLE fines (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_id      BIGINT UNIQUE REFERENCES loans (id) ON DELETE SET NULL,
    card_number  VARCHAR(7)    NOT NULL REFERENCES readers (card_number),
    book_isbn    VARCHAR(13)   NOT NULL,
    book_title   VARCHAR(255)  NOT NULL,
    days_overdue INT           NOT NULL CHECK (days_overdue > 0),
    amount       NUMERIC(10,2) NOT NULL CHECK (amount > 0),
    accrued_on   DATE          NOT NULL,
    paid_on      DATE,
    CHECK (paid_on IS NULL OR paid_on >= accrued_on)
);
CREATE INDEX idx_fines_unpaid ON fines (card_number) WHERE paid_on IS NULL;
CREATE INDEX idx_fines_accrued_on ON fines (accrued_on);
CREATE INDEX idx_fines_paid_on ON fines (paid_on) WHERE paid_on IS NOT NULL;
```

### V10__audit_log.sql

```sql
CREATE TABLE audit_log (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at  TIMESTAMPTZ  NOT NULL,
    username    VARCHAR(50)  NOT NULL,
    action      VARCHAR(20)  NOT NULL CHECK (action IN ('BOOK_CREATED', 'BOOK_UPDATED', 'BOOK_DELETED',
                                                        'LOAN_ISSUED', 'LOAN_RETURNED', 'FINE_PAID', 'USER_CREATED')),
    entity_type VARCHAR(20)  NOT NULL,
    entity_id   VARCHAR(64)  NOT NULL,
    description VARCHAR(500) NOT NULL
);
CREATE INDEX idx_audit_created_at ON audit_log (created_at DESC);
CREATE INDEX idx_audit_username ON audit_log (username);
CREATE INDEX idx_audit_action ON audit_log (action);
```

### V11__optimistic_versions.sql

```sql
ALTER TABLE loans        ADD COLUMN version INT NOT NULL DEFAULT 0;
ALTER TABLE reservations ADD COLUMN version INT NOT NULL DEFAULT 0;
ALTER TABLE fines        ADD COLUMN version INT NOT NULL DEFAULT 0;
```

### Схема после ЛР 10

```mermaid
erDiagram
    books ||--o{ book_authors : ""
    authors ||--o{ book_authors : ""
    books ||--o{ loans : "выдаётся"
    readers ||--o{ loans : "берёт"
    books ||--o{ reservations : "бронируется"
    readers ||--o{ reservations : "бронирует"
    readers ||--o{ fines : "платит"
    loans |o--o| fines : "штраф за"
    readers |o--o| users : "учётная запись"
    users ||--o{ refresh_tokens : ""
    books { varchar isbn PK  varchar title  int year  int copies  int version }
    authors { bigint id PK  varchar name UK }
    readers { varchar card_number PK  varchar full_name  varchar category }
    loans { bigint id PK  varchar book_isbn FK  varchar card_number FK  date issued_on  date due_on  date returned_on  int version }
    reservations { bigint id PK  varchar book_isbn FK  varchar card_number FK  timestamptz created_at  varchar status  date held_until  int version }
    fines { bigint id PK  bigint loan_id FK  varchar card_number FK  varchar book_isbn  varchar book_title  int days_overdue  numeric amount  date accrued_on  date paid_on  int version }
    users { bigint id PK  varchar username UK  varchar password_hash  varchar role  varchar card_number FK  boolean enabled }
    refresh_tokens { bigint id PK  bigint user_id FK  varchar token_hash  timestamptz expires_at }
    audit_log { bigint id PK  timestamptz created_at  varchar username  varchar action  varchar entity_type  varchar entity_id  varchar description }
```

`audit_log` намеренно без внешних ключей (переживает удаление объектов). Таблицы `persons`
(доп. фича ЛР 5) и `flyway_schema_history` на схеме не показаны.

---

## 11. Конфигурация

Новые параметры ЛР 10:

| Параметр / переменная | Умолчание | Смысл | Проверка |
|---|---|---|---|
| `app.reservations.hold-days` | `3` | на сколько дней закрепляется экземпляр (день возврата + 2) | `@Min(1) @Max(30)` |
| `app.reservations.expiry-cron` / `APP_RESERVATION_EXPIRY_CRON` | `0 0 1 * * *` | когда снимаются истёкшие закрепления | корректное cron-выражение Spring |
| `TZ` (Compose, `.env`) | `Asia/Bishkek` | часовой пояс JVM в контейнере: «сегодня» для выдач, сроков, штрафов | — |

Остальные параметры ЛР 6–9 без изменений (`JWT_SECRET`, `ADMIN_*`, `DB_*`, `APP_PORT`,
`APP_STORAGE_DIR`, `APP_OVERDUE_CRON`, `APP_DUE_SOON_CRON`, `APP_OPENLIBRARY_*`, `PROMETHEUS_PORT`,
`GRAFANA_*`) — таблица в README.

---

## 12. Тесты и покрытие

Запуск: `./mvnw clean verify` (нужен Docker для Testcontainers). Результат на 2026-12-08:
**385 тестов, 0 ошибок**, `BUILD SUCCESS`, «All coverage checks have been met».

| Класс | Тестов | Что проверяет |
|---|---|---|
| `service.ReservationServiceTest` **(новый)** | 16 | бронь: создание, есть свободные, чужое закрепление, повтор, > 3, на руках, нет книги; закрепление первого + событие; без свободных — очередь не трогается; отмена: чужая, закреплённой (следующему), выполненной; истечение → следующему; `fulfill`; место в очереди; запрещённые переходы |
| `web.ReservationIntegrationTest` **(новый)** | 3 | «возврат → закрепление → уведомление только держателю → 409 другому → выдача держателю», `available`, удаление книги с бронями; истечение → следующему, отмена освобождает место; роли и 409 |
| `service.FineServiceTest` **(новый)** | 12 | ставки 4 сочетаний, `fineFor(0)`, начисление, оплата, 404, повторная, дата раньше начисления, фильтры |
| `web.FineIntegrationTest` **(новый)** | 2 | полный сценарий штрафа и отчёта; возврат в срок без штрафа |
| `web.AuditIntegrationTest` **(новый)** | 1 | все действия, авторы записей, откат пакетной выдачи, фильтры, 400/403, страница |
| `service.LastCopyRaceTest` | 2 | гонка последнего экземпляра; **двойной возврат: один штраф, одна запись журнала** |
| `service.LibraryServiceTest` | 18 | + правило 6, правка книги с закреплениями и очередью, удаление книги с бронями |
| `security.SecurityMatrixTest` | 91 | + строки ЛР 10: `/api/admin/audit`, `/api/fines/**`, `/api/reports/fines`, `/api/reservations`, `/api/me/fines`, `/api/me/reservations` |
| `web.WebPagesIntegrationTest` | 29 | + штрафы на «Мои книги», «Выдачи», «Отчёты»; веб-регистрация (4 теста) |
| `repository.RepositoryTest` | 20 | миграции V1–V11 |
| остальные классы (ЛР 3–9) | 191 | без изменений по смыслу |

Покрытие JaCoCo (`target/site/jacoco/index.html`; исключены DTO, исключения, `config`, точка входа):

| Пакет | Строки | Ветви |
|---|---|---|
| `entity` | 90,8 % (314/346) | 76,2 % |
| `repository` | 99,1 % (105/106) | 84,6 % |
| `service` | 91,9 % (760/827) | 81,7 % |
| `web` | 88,4 % (540/611) | 67,4 % |
| **итого** | **91,0 %** | **76,6 %** |

---

## 13. Запуск с нуля

```bash
git clone git@github.com:Atambek07/JAVA_LAB_10.git && cd JAVA_LAB_10
cp .env.example .env            # заполнить DB_PASSWORD, JWT_SECRET (≥ 32 символов), ADMIN_PASSWORD, GRAFANA_ADMIN_PASSWORD
docker compose up --build -d
docker compose ps               # db, app — healthy
```

| Адрес | Что |
|---|---|
| `http://localhost:${APP_PORT}` (по умолчанию 8080) | веб-интерфейс, `/login` |
| `http://localhost:${APP_PORT}/api/...` | REST API |
| `http://localhost:9091/actuator/...` внутри контейнера `app` | Actuator (prod) |
| `http://localhost:${PROMETHEUS_PORT}`, `http://localhost:${GRAFANA_PORT}` | Prometheus, Grafana |
| `ws://localhost:${APP_PORT}/ws` | STOMP (после входа) |

Локально без Docker для приложения (профиль dev, Swagger включён):

```bash
export JAVA_HOME=/home/atambek/.jdks/ms-21.0.12.1
docker compose up -d db
set -a; . ./.env; set +a
./mvnw spring-boot:run          # http://localhost:8080/swagger-ui.html
```

---

## 14. Известные ограничения и долги

1. **`expireHolds` выполняется одной транзакцией на все книги.** Ошибка на одной книге (например,
   конфликт версии с одновременной выдачей) откатывает снятие закреплений по всем; Spring запишет
   исключение в лог, повтор — в следующую ночь. Для учебного объёма приемлемо; улучшение — отдельная
   транзакция на книгу.
2. **Open Library и DNS.** На машине разработки DNS-сервер отвечает SERVFAIL на `openlibrary.org`;
   сведения о книге возвращают 502, а `GET /actuator/health` администратору — 503 (компонент DOWN).
   Готовность (`/readiness`) от Open Library не зависит, контейнер остаётся `healthy`.
3. **`/actuator/health` в целом DOWN при недоступном Open Library** (решение ЛР 9: индикатор входит в
   общий статус, но не в readiness). Если это мешает мониторингу — вынести индикатор в отдельную группу.
4. **Время в журнале** хранится как `Instant` и в API выводится в UTC (`…Z`); на странице `/admin/audit`
   — в часовом поясе сервера.
5. **Читатель без учётной записи** (заведён библиотекарем через `/api/readers`) уведомление о
   закреплении не получает — оно видно только в очереди у библиотекаря.
6. **Выдача «в прошлом»** для демонстрации штрафа создаётся прямым `INSERT` (иначе пришлось бы ждать
   срок); у такой выдачи нет записи `LOAN_ISSUED` в журнале.
7. Старые handoff ЛР 3–9 ссылаются на пути `/home/atambek/LibraryProject_Lab*` — проекты переехали в
   `~/Workspace/02_UNIVERSITY_LABS/01_Java_Course/`.
