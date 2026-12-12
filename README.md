# ЛР 10 — Итоговый проект: бронирование, штрафы, журнал действий, качество, демонстрация

**Курс Java** · Кыргызский государственный технический университет им. И. Раззакова

![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot 4.1.2](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?logo=springboot)
![Spring Security 7.1.2](https://img.shields.io/badge/Spring%20Security-7.1.2-6DB33F?logo=springsecurity)
![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql)
![Docker Compose](https://img.shields.io/badge/Docker%20Compose-ready-2496ED?logo=docker)
![Prometheus](https://img.shields.io/badge/Prometheus-v3.5-E6522C?logo=prometheus)
![Grafana](https://img.shields.io/badge/Grafana-12.1-F46800?logo=grafana)
![Tests 387](https://img.shields.io/badge/tests-387%20passed-brightgreen)
[![CI](https://github.com/Atambek07/JAVA_LAB_10/actions/workflows/ci.yml/badge.svg)](https://github.com/Atambek07/JAVA_LAB_10/actions/workflows/ci.yml)
![Coverage 91.0%](https://img.shields.io/badge/line%20coverage-91.0%25-brightgreen)
[![Release](https://img.shields.io/github/v/release/Atambek07/JAVA_LAB_10?label=release)](https://github.com/Atambek07/JAVA_LAB_10/releases/latest)

[![Live](https://img.shields.io/badge/live-Render-46E3B7)](https://library-5bap.onrender.com/books)

**Живое приложение:** <https://library-5bap.onrender.com/books> — регистрация, вход, каталог, бронь работают как локально (бесплатный тариф Render: после 15 минут простоя сервис засыпает, первый заход ждёт около минуты).
Готовые демо-учётки (пароль `Demo12345`, показан и на странице входа): `reader` — сразу может забронировать «Чистый код», у которого нет свободных экземпляров; `reader2` — держит эту книгу; `librarian` — возврат закрепит книгу за первым в очереди.
Деплой описан в [`render.yaml`](render.yaml); пароль администратора — в Render → `library` → Environment → `ADMIN_PASSWORD`.

## Содержание

1. [О проекте](#о-проекте)
2. [Что нового в ЛР 10](#что-нового-в-лр-10)
   - [Скриншоты интерфейса](#скриншоты-интерфейса)
3. [Все возможности системы](#все-возможности-системы)
4. [Технологии и версии](#технологии-и-версии)
5. [Архитектура](#архитектура)
6. [Структура проекта](#структура-проекта)
7. [База данных и файлы](#база-данных-и-файлы)
8. [Требования к окружению](#требования-к-окружению)
9. [Запуск с нуля — пошагово](#запуск-с-нуля--пошагово)
10. [Переменные окружения и конфигурация](#переменные-окружения-и-конфигурация)
11. [Адреса](#адреса)
12. [Роли и права доступа](#роли-и-права-доступа)
13. [API](#api)
14. [Формат ошибок](#формат-ошибок)
15. [Тесты](#тесты)
16. [Сценарий проверки лабы (демонстрация)](#сценарий-проверки-лабы-демонстрация)
17. [Решение проблем](#решение-проблем)
18. [Документация](#документация)
   - [Релизы и темы репозитория](#релизы-и-темы-репозитория)
19. [История лаб](#история-лаб)
20. [Автор](#автор)

---

## О проекте

**«Библиотека»** — система учёта каталога книг, читателей и выдач:
- выдача и возврат с проверкой шести бизнес-правил: лимит по категории читателя, просрочки, неоплаченные штрафы, свободные экземпляры с учётом броней;
- **бронирование** книг с очередью и закреплением экземпляра;
- **штрафы** за просрочку;
- **журнал действий** пользователей;
- поиск, отчёты, обложки, сведения из Open Library;
- учётные записи с ролями.

Работа идёт через **REST API** с JWT и через **веб-интерфейс** (Thymeleaf + HTMX, уведомления по
WebSocket). Вся система запускается одной командой `docker compose up --build` вместе с PostgreSQL,
Prometheus и Grafana.

**Цель ЛР 10** (из методички): закрепить знания и навыки ЛР 1–9; самостоятельно спроектировать и
реализовать новую функциональность во всех слоях приложения (база данных, сервисы, REST API,
веб-интерфейс, тесты); подготовить документацию и продемонстрировать работу системы.

**Место в цепочке:** основано на ЛР 9 ([`JAVA_LAB_9`](https://github.com/Atambek07/JAVA_LAB_9)).
ЛР 10 — итоговая и последняя, в ней сдаётся и защищается вся система.

## Что нового в ЛР 10

| Задание | Что сделано | Где в коде | Как проверить |
|---|---|---|---|
| 1. Бронирование | Если свободных экземпляров нет, читатель бронирует книгу: `POST /api/me/reservations` или кнопка «Забронировать» на карточке. Не более 1 активной брони на книгу и 3 всего. Брони стоят в очереди по времени создания. При возврате экземпляр закрепляется за первым в очереди на 3 дня (день возврата и ещё два), выдать его другому нельзя. Читатель получает уведомление в личную очередь WebSocket. Ночная задача (01:00) снимает истёкшие закрепления и передаёт книгу следующему. Читатель может отменить бронь, библиотекарь видит очереди | `entity/Reservation.java`, `service/ReservationService.java`, `ReservationExpiryJob`, `ReservationNotifier`, `web/MeController.java`, `ReservationController.java`, `CatalogPageController.java`, `V8__reservations.sql` | `ReservationServiceTest` (16), `ReservationIntegrationTest`; демонстрация, шаг 5 |
| 2. Штрафы | При возврате с просрочкой начисляется штраф: ставка за день (STUDENT 5, TEACHER 3, GUEST 10 сом) задана в `ReaderCategory`, в БД `numeric(10,2)`, в Java `BigDecimal`. **Шестое правило выдачи:** при неоплаченных штрафах выдача отклоняется с 409. Оплату отмечает библиотекарь: `POST /api/fines/{id}/pay`. Читатель видит штрафы на «Мои книги». Отчёт `GET /api/reports/fines?year=` строится одним SQL-запросом с `GROUP BY` по месяцам | `entity/Fine.java`, `ReaderCategory.java`, `service/FineService.java`, `LibraryService.java`, `repository/ReportRepository.java`, `web/FineController.java`, `V9__fines.sql` | `FineServiceTest` (12), `FineIntegrationTest`; демонстрация, шаг 6 |
| 3. Журнал действий | Таблица `audit_log` (время, пользователь, действие, тип и id объекта, описание) для 7 действий. Запись идёт **в той же транзакции**, что и действие (`Propagation.MANDATORY`): откат действия откатывает и запись. Журнал доступен администратору: `GET /api/admin/audit` и страница `/admin/audit` с фильтрами по пользователю, действию и периоду и с пагинацией | `entity/AuditEntry.java`, `service/AuditService.java`, `web/AdminController.java`, `AuditPageController.java`, `templates/admin/audit.html`, `V10__audit_log.sql` | `AuditIntegrationTest` (откат пакетной выдачи — записей нет) |
| 4. Качество | `./mvnw verify` зелёный: 387 тестов, покрыто **91,0 %** строк при пороге 70 %. Сборка с `-Xlint:all` + `failOnWarning`, предупреждений нет. Пакеты строго `entity`, `repository`, `service`, `web`, `config`; контроллеры не обращаются к репозиториям. Все ошибки возвращаются в формате ProblemDetail с `requestId` | `pom.xml`, `ApiExceptionHandler.java`, `ReportService.java` | `./mvnw clean verify` |
| 5. Документация | этот README; [`docs/lab10/`](docs/lab10/) | — | раздел «Документация» |
| 6. Демонстрация | Сценарий проверен на пустой БД после `docker compose up --build`. Скрипт `docs/lab10/demo.sh` проходит все шаги через REST, уведомление показывается в браузере | `docs/lab10/demo.sh`, `docs/lab10/LAB10_COMPLETE_GUIDE.md` (глава 9) | раздел «Сценарий проверки лабы» |

После независимой критики добавлены:
- оптимистическая блокировка `@Version` у выдач, броней и штрафов (V11): двойной возврат или двойная оплата дают 409, а не дубль;
- блокировка читателя, чтобы параллельными запросами нельзя было обойти лимит в 3 брони;
- правка числа экземпляров учитывает закрепления, а новые экземпляры сразу уходят ожидающим в очереди;
- книгу с активными бронями нельзя удалить (409);
- фильтр `available=true` учитывает закреплённые экземпляры.

**Редизайн интерфейса.** Сделан под тему библиотеки:
- шапка с подсветкой текущего раздела и плашкой пользователя с ролью, у гостя — «Войти» и одна кнопка «Регистрация»;
- вход и регистрация — одна страница с переключателем и «полкой» корешков;
- обложки в каталоге, цветные метки статусов, отчёты в панелях;
- сетка отступов 4 px, отклик кнопок на нажатие, вёрстка под телефон.

Сделано по руководствам apple-design и unslop. Стили — `static/css/app.css`.

**Регистрация через веб.** На странице входа есть ссылка «Зарегистрироваться как читатель», в шапке у гостя — «Регистрация». Страница `/register`: ФИО, категория, имя пользователя, пароль с повтором. Работает тот же `AuthService.registerReader`, что и `POST /api/auth/register`: читатель получает номер билета автоматически, в журнал пишется `USER_CREATED`. Ошибки показываются под полями, а после успеха открывается вход с сообщением «Регистрация прошла: читательский билет R-…» и уже подставленным именем.
Код: `web/RegisterPageController.java`, `RegisterForm.java`, `templates/register.html`. Тесты: 4 теста в `WebPagesIntegrationTest`.

После демонстрации добавлены:
- часовой пояс `TZ=Asia/Bishkek` в контейнере, чтобы даты выдач и сроков шли по местному времени;
- ошибки 400 на отсутствующий или неверный параметр запроса — по-русски и с `requestId`.

## Скриншоты интерфейса

Сняты 2026-12-08 со стека `docker compose up --build` (профиль prod) в окне 1280×800. Данные созданы
сценарием `docs/lab10/demo.sh`; обложки — тестовые картинки, загруженные через `PUT /api/books/{isbn}/cover`.

**Вход и каталог.** Своя страница входа (`formLogin`) и каталог: поиск без перезагрузки (HTMX),
пагинация по 10, колонка «Свободно» с учётом закреплённых экземпляров. Кнопки «Изменить» и «Удалить»
видит только персонал.

| Вход (ссылка на регистрацию) | Каталог (библиотекарь) |
|---|---|
| ![Вход](docs/lab10/img/screens/01-login.png) | ![Каталог](docs/lab10/img/screens/02-catalog.png) |

**Регистрация читателя.** Ссылка со страницы входа ведёт на `/register`. Ошибки показываются под полями,
введённые данные сохраняются, пароль обратно не подставляется. После успеха открывается вход с номером
выданного билета.

| Форма регистрации | Ошибка: пароли не совпадают | Успех: билет выдан |
|---|---|---|
| ![Регистрация](docs/lab10/img/screens/12-register.png) | ![Ошибка](docs/lab10/img/screens/13-register-errors.png) | ![Успех](docs/lab10/img/screens/14-register-success.png) |

**Карточка книги и бронирование (ЛР 10, задание 1).** Если свободных экземпляров нет, читатель видит кнопку
«Забронировать». Библиотекарь на той же карточке видит очередь броней: первый читатель — с закреплённым
экземпляром, остальные ждут.

| Читатель: «Забронировать» | Библиотекарь: очередь броней |
|---|---|
| ![Бронь](docs/lab10/img/screens/07-book-card-reserve.png) | ![Очередь](docs/lab10/img/screens/03-book-card-queue.png) |

**Уведомление в реальном времени.** Библиотекарь возвращает книгу, экземпляр закрепляется за первым в
очереди, и читателю сразу приходит всплывающее уведомление по WebSocket (личная очередь
`/user/queue/notifications`). Страницу перезагружать не нужно.

![Уведомление о закреплении](docs/lab10/img/screens/08-ws-notification.png)

**Выдачи и штрафы (ЛР 10, задание 2).** На странице библиотекаря — форма выдачи, активные выдачи
(просроченная подсвечена) и неоплаченные штрафы с кнопкой «Отметить оплату» (HTMX). Читатель на «Мои книги»
видит свои выдачи, штрафы с суммой к оплате и брони.

| Библиотекарь: выдачи и штрафы | Читатель: «Мои книги» |
|---|---|
| ![Выдачи](docs/lab10/img/screens/04-loans-fines.png) | ![Мои книги](docs/lab10/img/screens/09-my-books-fines.png) |

**Отчёты и журнал действий (ЛР 10, задания 2–3).** «Отчёты» показывают популярные книги, выдачи по
категориям, просмотры и штрафы по месяцам за выбранный год. Журнал действий доступен только администратору:
фильтры по пользователю, действию и периоду, пагинация по 20.

| Отчёты | Журнал действий (администратор) |
|---|---|
| ![Отчёты](docs/lab10/img/screens/05-reports.png) | ![Журнал](docs/lab10/img/screens/10-audit-log.png) |

| Журнал с фильтром `USER_CREATED` | Форма редактирования книги (ЛР 8) |
|---|---|
| ![Фильтр журнала](docs/lab10/img/screens/11-audit-filter.png) | ![Редактирование](docs/lab10/img/screens/06-book-edit.png) |

## Все возможности системы

**ЛР 1–2 — основы Java, коллекции, файлы:** доменные классы (книга, журнал, читатель,
выдача), `Isbn` с проверкой формата (ISBN-10/13, дефисы и пробелы убираются), категории
читателей с лимитами и сроками, импорт каталога из CSV, отчёты (`Library`, `LibraryReports`,
`BookCsvImporter`, `ReportWriter`).

**ЛР 3 — REST API:** CRUD книг, регистрация читателей, выдача и возврат книг, DTO и
валидация, ошибки в формате ProblemDetail (RFC 9457), Swagger UI.

**ЛР 4 — PostgreSQL и JPA:** схема и начальные данные через Flyway, сущности JPA, Spring
Data репозитории, отчёты через `JdbcClient`, транзакции, пакетная выдача с полным откатом.

**ЛР 5 — поиск, пагинация, тесты:** пагинация и сортировка (`PageResponse`), динамический
поиск книг и выдач (`Specification`), оптимистическая блокировка (`@Version`), тесты
Mockito / `@WebMvcTest` / `@DataJpaTest` / Testcontainers, JaCoCo ≥ 60 %; доп. фича — персоны с ИНН.

**ЛР 6 — безопасность:** учётные записи и роли, BCrypt, JWT, refresh-токены, правила
доступа по URL и методам, читатель видит только свои данные, 401/403 в ProblemDetail.

**ЛР 7 — интеграция и многопоточность:** сведения о книгах из Open Library с тайм-аутами,
кэшем и повторными попытками; параллельный пакетный запрос на виртуальных потоках; счётчик
просмотров без гонок; пессимистическая блокировка выдачи; обложки PNG/JPEG с миниатюрами в
фоне; импорт каталога из CSV; ежедневный отчёт о просрочках и его безопасное скачивание.

**ЛР 8 — веб-интерфейс:** страницы каталога, карточки, форм книги, выдач, «Мои книги» и
отчётов; вход через форму; поиск и операции без перезагрузки (HTMX); обновление таблицы
выдач и напоминания читателям в реальном времени (WebSocket/STOMP).

**ЛР 9 — эксплуатация:** образ Docker и запуск всей системы через Compose (PostgreSQL, приложение,
Prometheus, Grafana) с healthcheck и томами; профили dev/prod; типизированная проверяемая конфигурация
`AppProperties`; Actuator (health с пробами, info, metrics); бизнес-метрики выдач и Open Library;
идентификатор запроса во всех ответах и строках журнала, JSON-журнал в prod; корректная остановка;
панель мониторинга в Grafana.

**ЛР 10 — итоговый проект:**
- бронирование книг: очередь, закрепление экземпляра на 3 дня, уведомление по WebSocket, ночное снятие истёкших закреплений, отмена брони, очереди у библиотекаря;
- штрафы за просрочку: точные суммы в `BigDecimal`, шестое правило выдачи, оплата, отчёт по месяцам;
- журнал действий пользователей с фильтрами и страницей администратора;
- оптимистическая блокировка выдач, броней и штрафов;
- строгие пакеты по слоям, сборка без предупреждений компилятора, покрытие строк ≥ 70 %.

## Технологии и версии


Версии — из `mvn dependency:list` собранного проекта. В ЛР 10 новых зависимостей нет.

| Компонент | Версия | Зачем |
|---|---|---|
| Java | 21 | язык, records, виртуальные потоки |
| Spring Boot (`spring-boot-starter-web`) | 4.1.2 | REST API, встроенный Tomcat 11.0.27, `RestClient` (Spring Framework 7.0.10) |
| `spring-boot-starter-validation` | 4.1.2 | Jakarta Bean Validation для DTO |
| `spring-boot-starter-data-jpa` | 4.1.2 | Spring Data JPA + Hibernate 7.4.13.Final |
| `spring-boot-starter-flyway` + `flyway-database-postgresql` | Flyway 11.10.1 | миграции схемы |
| `postgresql` (JDBC) | 42.7.14 | драйвер PostgreSQL 17 |
| `springdoc-openapi-starter-webmvc-ui` | 3.1.1 | OpenAPI и Swagger UI |
| `spring-boot-starter-security` | Spring Security 7.1.2 | фильтры безопасности, BCrypt, `@PreAuthorize` |
| `spring-boot-starter-oauth2-resource-server` | 7.1.2, Nimbus JOSE+JWT 10.9.1 | выпуск и проверка JWT |
| **`spring-boot-starter-cache`** (ЛР 7) | 4.1.2 | `@EnableCaching`, `@Cacheable` |
| **`com.github.ben-manes.caffeine:caffeine`** (ЛР 7) | 3.2.4 | кэш в памяти с TTL 10 мин |
| `spring-context` (в составе Boot) | 7.0.10 | `@Scheduled`, `@Async`, `@Retryable`, `@EnableResilientMethods` |
| `spring-boot-starter-webmvc-test` (test) | 4.1.2 | MockMvc, JUnit 6.0.3, AssertJ, Mockito, `MockRestServiceServer` |
| `spring-boot-starter-data-jpa-test` (test) | 4.1.2 | `@DataJpaTest` |
| `spring-boot-starter-security-test` (test) | 7.1.2 | `jwt()`, `@WithMockUser` |
| `spring-boot-testcontainers`, `testcontainers-postgresql`, `testcontainers-junit-jupiter` (test) | Testcontainers 2.0.5 | PostgreSQL 17 в контейнере для тестов |
| `jacoco-maven-plugin` | 0.8.12 | покрытие: строки ≥ 70 % (ЛР 10), инструкции и ветви ≥ 60 % |
| `maven-compiler-plugin` | 3.15.0 | ЛР 10: `-Xlint:all` + `failOnWarning` — предупреждение ломает сборку |
| PostgreSQL (Docker) | 17 | база данных |
| Open Library API | — | внешний сервис `https://openlibrary.org/isbn/{isbn}.json` |
| `spring-boot-starter-thymeleaf` | Thymeleaf 3.1 | серверные HTML-шаблоны (ЛР 8) |
| `thymeleaf-extras-springsecurity6` | 3.1.5.RELEASE | `sec:authorize`, `sec:authentication` в шаблонах |
| `htmx.org` (WebJar) | 2.0.11 | частичное обновление страниц |
| `spring-boot-starter-websocket` | 4.1.2 | WebSocket + STOMP, простой брокер |
| `spring-security-messaging` | 7.1.2 | права на STOMP-сообщения (`@EnableWebSocketSecurity`) |
| `@stomp/stompjs` (WebJar `stomp__stompjs`) | 7.3.0 | STOMP-клиент в браузере |
| `webjars-locator-lite` | 1.1.5 | пути `/webjars/...` без номера версии |
| `spring-boot-starter-actuator` (ЛР 9) | 4.1.2 | health, info, metrics, probes |
| `micrometer-registry-prometheus` (ЛР 9) | Micrometer 1.17.2 | `/actuator/prometheus` |
| Hibernate Validator | 9.1.5.Final | ограничения `AppProperties` (`@DurationMin`, `@URL`) |
| Maven Wrapper → Maven (ЛР 9) | 3.3.4 → 3.9.11 | сборка без установленного Maven (`./mvnw`) |
| `eclipse-temurin:21-jdk` / `eclipse-temurin:21-jre-alpine` (ЛР 9) | 21 | этап сборки / итоговый образ |
| `prom/prometheus` (ЛР 9) | v3.5.0 | сбор метрик |
| `grafana/grafana` (ЛР 9) | 12.1.1 | панель мониторинга |
| Docker Compose | v2+ (проверено v5.6.1) | запуск всей системы |

## Архитектура

```mermaid
flowchart LR
    user[Браузер / curl] -->|:8080| RID
    subgraph app["контейнер app (prod, uid 10001)"]
        RID[RequestIdFilter<br/>X-Request-Id → MDC,<br/>строка журнала] --> SEC
        subgraph SEC[Spring Security]
            API["API-цепочка @Order(1)<br/>/api/**, /actuator/**: JWT"]
            WEB["веб-цепочка @Order(2)<br/>formLogin, сессия, CSRF"]
        end
        SEC --> CTRL[web: REST- и Page-контроллеры, @Valid]
        CTRL --> SVC[service: LibraryService, ReservationService,<br/>FineService, AuditService, LoanMetrics …]
        SVC --> REPO[repository: Spring Data JPA, JdbcClient]
        SVC --> OLC[OpenLibraryClient<br/>кэш, повторы, Timer]
        CTRL -.ошибки.-> EH[ApiExceptionHandler<br/>ProblemDetail + requestId]
        MGMT["Actuator :9091<br/>health, info, metrics, prometheus"]
    end
    REPO --> DB[(db: PostgreSQL 17<br/>том library-db-data)]
    SVC --> FS[(том library-storage<br/>covers/, reports/)]
    OLC --> OL[(openlibrary.org)]
    PROM[prometheus :9090] -->|15 с| MGMT
    GRAF[grafana :3000] --> PROM
    HC[healthcheck Compose] -->|readiness| MGMT
```

**Путь запроса:** `RequestIdFilter` (идентификатор, таймер) → Spring Security (API-цепочка с JWT для
`/api/**` и `/actuator/**`, веб-цепочка с формой входа и CSRF для страниц; фильтр `rememberUser()`
запоминает имя для журнала) → контроллер → валидация `@Valid` → сервис (`@PreAuthorize`, транзакция,
блокировка строки книги при выдаче, брони и возврате, **запись в `audit_log` в той же транзакции**, метрики и
уведомления после фиксации) → репозиторий → PostgreSQL / Open Library
через кэш и повторы / файлы → ответ; ошибка → `ApiExceptionHandler` → ProblemDetail с `requestId` (API)
или HTML-страница (веб) → строка журнала «метод путь код мс requestId user».

| Пакет | Назначение |
|---|---|
| `kg.course.library` | только `LibraryApplication` (точка входа) |
| `kg.course.library.config` | `AppProperties`, `SecurityConfig`, `OpenApiConfig`, `LibraryConfig` (`Clock`), `OpenLibraryConfig`, `BackgroundConfig`, `WebSocketConfig`, `WebSocketSecurityConfig` |
| `kg.course.library.entity` | JPA-сущности и значения: `Book`, `Author`, `Reader`, `Loan`, `Person`, `User`, `Role`, `RefreshToken`, `Isbn`, `ReaderCategory`; **ЛР 10:** `Reservation`, `ReservationStatus`, `Fine`, `AuditEntry`, `AuditAction` |
| `kg.course.library.repository` | Spring Data репозитории, `Specification`, `ReportRepository` (`JdbcClient`); **ЛР 10:** `ReservationRepository`, `FineRepository`, `AuditRepository` |
| `kg.course.library.service` | `LibraryService` (6 правил выдачи), `PersonService`, JWT и вход, Open Library, файлы, отчёты (`ReportService`), события и напоминания, метрики, исключения; **ЛР 10:** `ReservationService`, `ReservationExpiryJob`, `ReservationNotifier`, `FineService`, `AuditService` |
| `kg.course.library.web` | REST- и Page-контроллеры, DTO, `ApiExceptionHandler`, `RequestIdFilter`; **ЛР 10:** `ReservationController`, `FineController`, `AuditPageController`, `/api/admin/audit` в `AdminController` |

Контроллеры работают только с сервисами (`ReportService` между контроллерами отчётов и `ReportRepository`).

## Структура проекта

```
library/
├── Dockerfile                      # ЛР 9: многоэтапная сборка (21-jdk → 21-jre-alpine), слои, uid 10001
├── .dockerignore                   # ЛР 9: target, IDE, .env, .git, docs, storage
├── compose.yaml                    # ЛР 9: db + app + prometheus + grafana, healthcheck, тома, name: library-lab10, TZ=Asia/Bishkek
├── .env.example                    # ЛР 9: все переменные окружения с описанием (.env — не в git)
├── render.yaml                     # деплой на Render: приложение + PostgreSQL, профили prod,demo
├── .github/workflows/ci.yml        # CI: ./mvnw verify на каждый push и pull request
├── mvnw, mvnw.cmd, .mvn/wrapper/   # ЛР 9: Maven Wrapper (Maven 3.9.11)
├── pom.xml                         # зависимости, build-info, -Xlint:all + failOnWarning, JaCoCo ≥ 70 % строк
├── monitoring/
│   ├── prometheus.yml              # опрос app:9091/actuator/prometheus каждые 15 с
│   └── grafana/
│       ├── provisioning/           # источник данных Prometheus и загрузка панелей
│       └── dashboards/library.json # панель «Библиотека — ЛР 9»
├── books.csv                       # каталог для импорта (ЛР 2, POST /api/books/import)
├── README.md
├── docs/lab3 … lab10/              # документация по лабам (lab10: гайд, API, ответы, demo.sh)
└── src/
    ├── main/java/kg/course/library/
    │   ├── config/                 # AppProperties, Security, OpenLibrary, Background, WebSocket …
    │   ├── LibraryApplication.java # точка входа
    │   ├── entity/                 # JPA-сущности; ЛР 10: Reservation, Fine, AuditEntry
    │   ├── repository/             # репозитории и спецификации
    │   ├── service/                # LibraryService; ЛР 10: ReservationService, FineService, AuditService; JWT, Open Library, файлы …
    │   └── web/                    # REST и страницы, DTO, ApiExceptionHandler, RequestIdFilter
    ├── main/resources/
    │   ├── application.properties       # общее: БД, JWT, Open Library, Actuator, graceful (секреты — из env)
    │   ├── application-dev.properties   # ЛР 9: SQL, DEBUG, Swagger
    │   ├── application-prod.properties  # ЛР 9: INFO, без Swagger, порт 9091, JSON-журнал, prometheus
    │   ├── db/migration/V1…V11          # миграции Flyway (ЛР 10: V8 брони, V9 штрафы, V10 журнал, V11 версии)
    │   └── templates/, static/          # страницы ЛР 8; ЛР 10: admin/audit.html, штрафы и брони на страницах
    └── test/java/kg/course/library/
        ├── config/                 # ЛР 9: AppPropertiesTest, ProfilesIntegrationTest, TestAppProperties
        ├── web/                    # ЛР 10: ReservationIntegrationTest, FineIntegrationTest, AuditIntegrationTest; страницы, WebSocket …
        ├── service/                # ЛР 10: ReservationServiceTest, FineServiceTest; LibraryServiceTest, LastCopyRaceTest …
        ├── security/               # SecurityMatrixTest, AuthIntegrationTest, …
        └── repository/, entity/    # @DataJpaTest (миграции V1–V11), инварианты
```

## База данных и файлы

```mermaid
erDiagram
    authors ||--o{ book_authors : ""
    books ||--o{ book_authors : ""
    books ||--o{ loans : ""
    readers ||--o{ loans : ""
    readers |o--o| users : "card_number"
    users ||--o{ refresh_tokens : ""
    books ||--o{ reservations : "ЛР 10"
    readers ||--o{ reservations : "ЛР 10"
    readers ||--o{ fines : "ЛР 10"
    loans |o--o| fines : "loan_id"
    authors { bigint id PK "identity"
              varchar name UK }
    books { varchar isbn PK "13 цифр"
            varchar title
            int year "CHECK >= 1450"
            int copies "CHECK >= 1"
            int version "@Version" }
    book_authors { varchar book_isbn PK,FK "ON DELETE CASCADE"
                   bigint author_id PK,FK }
    readers { varchar card_number PK "R-00000"
              varchar full_name
              varchar category "STUDENT|TEACHER|GUEST" }
    loans { bigint id PK
            varchar book_isbn FK
            varchar card_number FK
            date issued_on
            date due_on "CHECK >= issued_on"
            date returned_on "NULL = на руках"
            int version "ЛР 10, @Version" }
    reservations { bigint id PK
                   varchar book_isbn FK "ON DELETE CASCADE"
                   varchar card_number FK
                   timestamptz created_at "порядок очереди"
                   varchar status "WAITING|HELD|FULFILLED|CANCELLED|EXPIRED"
                   date held_until "обязателен для HELD"
                   int version }
    fines { bigint id PK
            bigint loan_id UK,FK "ON DELETE SET NULL"
            varchar card_number FK
            varchar book_isbn "копия"
            varchar book_title "копия"
            int days_overdue "CHECK > 0"
            numeric amount "numeric(10,2), CHECK > 0"
            date accrued_on
            date paid_on "NULL = не оплачен"
            int version }
    audit_log { bigint id PK
                timestamptz created_at
                varchar username "или system"
                varchar action "7 значений, CHECK"
                varchar entity_type "BOOK|LOAN|FINE|USER"
                varchar entity_id
                varchar description "≤ 500" }
    users { bigint id PK
            varchar username UK "≤ 50"
            varchar password_hash "BCrypt"
            varchar role "READER|LIBRARIAN|ADMIN"
            varchar card_number UK,FK "только у READER"
            boolean enabled }
    refresh_tokens { bigint id PK
                     bigint user_id FK "ON DELETE CASCADE"
                     varchar token_hash UK "SHA-256 hex"
                     timestamptz expires_at }
    persons { bigint id PK
              varchar name
              int age
              bigint inn UK "14 цифр" }
```

Ограничение `users`: `CHECK ((role = 'READER') = (card_number IS NOT NULL))`. Последовательность
`reader_card_seq` выдаёт номера билетов. При выдаче, возврате и брони строка `books` блокируется
(`SELECT … FOR NO KEY UPDATE`) до конца транзакции. **ЛР 10:**
- частичный уникальный индекс `ux_reservations_active_reader_book` разрешает одну активную бронь читателя на книгу;
- `audit_log` намеренно без внешних ключей: запись переживает удаление объекта;
- штраф хранит копию ISBN и названия книги.

| Миграция | Лаба | Что делает |
|---|---|---|
| `V1__init.sql` | 4 | `authors`, `books`, `book_authors`, `readers`, `loans`, индексы выдач |
| `V2__seed.sql` | 4 | 4 книги, 5 авторов, читатели R-00001…R-00003 |
| `V3__add.sql` | 5 | доп. фича: таблица `users` с ИНН + 2 записи |
| `V4__book_version.sql` | 5 | `books.version` для оптимистической блокировки |
| `V5__rename_users_to_persons.sql` | 6 | `users` → `persons` |
| `V6__auth_users.sql` | 6 | учётные записи `users`, `reader_card_seq` |
| `V7__refresh_tokens.sql` | 6 | `refresh_tokens` |
| `V8__reservations.sql` | 10 | брони: статусы, `held_until`, частичный уникальный индекс, индексы очереди |
| `V9__fines.sql` | 10 | штрафы: `numeric(10,2)`, CHECK, частичный индекс неоплаченных, индексы отчёта |
| `V10__audit_log.sql` | 10 | журнал действий, CHECK на 7 действий, индексы фильтров |
| `V11__optimistic_versions.sql` | 10 | `version` у `loans`, `reservations`, `fines` (оптимистическая блокировка) |

В ЛР 7–9 миграций не было. Следующий свободный номер — **V12**.

**Файлы (ЛР 7)** — в каталоге `app.storage.dir` (по умолчанию `./storage`):

```
storage/
├── covers/<ISBN>.png | <ISBN>.jpg          исходная обложка
├── covers/<ISBN>-small.png | .jpg          миниатюра шириной 200 px
└── reports/overdue-ГГГГ-ММ-ДД.csv          cardNumber;fullName;title;dueOn;daysOverdue
```

**Тома Docker (ЛР 9)** — проект Compose `library-lab10`:

| Том | Где монтируется | Что хранит |
|---|---|---|
| `library-lab10_library-db-data` | `db:/var/lib/postgresql/data` | данные PostgreSQL |
| `library-lab10_library-storage` | `app:/app/storage` | обложки и отчёты |
| `library-lab10_prometheus-data` | `prometheus:/prometheus` | временные ряды метрик |
| `library-lab10_grafana-data` | `grafana:/var/lib/grafana` | состояние Grafana |

`docker compose down` тома сохраняет; `docker compose down -v` их **удаляет** (все данные).

## Требования к окружению

| Что | Проверка |
|---|---|
| Docker + Docker Compose v2 (для запуска — больше ничего не нужно) | `docker --version`, `docker compose version` |
| Docker без sudo | `docker ps` выполняется без ошибки прав |
| Для разработки и тестов: JDK 21 | `java -version` → `21…` |
| Maven — не нужен (в проекте `./mvnw`) | `./mvnw -v` → `Apache Maven 3.9.11` |
| `openssl` (сгенерировать секрет), `curl`, `jq` (примеры) | `openssl version`, `curl --version`, `jq --version` |

## Запуск с нуля — пошагово

**1. Клонировать**

```bash
git clone git@github.com:Atambek07/JAVA_LAB_10.git
cd JAVA_LAB_10
```

**2. Файл `.env`** (в git не попадает)

```bash
cp .env.example .env
sed -i "s|^JWT_SECRET=.*|JWT_SECRET=$(openssl rand -base64 48 | tr -d '\n')|" .env
# вручную вписать в .env: DB_PASSWORD, ADMIN_PASSWORD (≥ 8 символов, буквы и цифры), GRAFANA_ADMIN_PASSWORD
chmod 600 .env
```

**3. Собрать и запустить всё**

```bash
docker compose up --build -d
```

Ожидается (первая сборка ≈ 3–4 минуты, дальше — секунды):

```
 Container library-lab10-db-1 Healthy
 Container library-lab10-app-1 Started
 Container library-lab10-prometheus-1 Started
 Container library-lab10-grafana-1 Started
```

**4. Проверить, что всё поднялось**

```bash
docker compose ps                     # app и db — (healthy)
curl -s 'localhost:8080/api/books?size=1' | jq .totalElements          # 4
curl -s -o /dev/null -w '%{http_code}\n' localhost:8080/api/readers     # 401 (без токена)
curl -sI localhost:8080/api/books | grep X-Request-Id                   # X-Request-Id: <uuid>
docker compose exec -T app wget -qO- localhost:9091/actuator/health     # {"groups":["liveness","readiness"],"status":"UP"}
docker compose logs app | grep 'profile is active'                      # … "prod" (строка JSON)
```

**5. Разработка без Docker для приложения** (профиль dev, Swagger, Actuator на 8080)

```bash
docker compose up -d db                       # только PostgreSQL на 127.0.0.1:${DB_PORT}
export JAVA_HOME=/path/to/jdk-21
./mvnw spring-boot:run                        # .env подхватывается (spring.config.import)
```

В IntelliJ IDEA: открыть `library/`, Run → `LibraryApplication`; переменные берутся из `.env`
(или Run Configuration → Environment variables).

**6. Тесты**

```bash
./mvnw clean verify     # 387 тестов, JaCoCo (строки ≥ 70 %); нужен запущенный Docker (Testcontainers)
```

**7. Остановка**

```bash
docker compose stop     # корректная остановка (graceful, до 20 с на текущие запросы)
docker compose down     # удалить контейнеры, тома остаются
```

## Переменные окружения и конфигурация

| Переменная / параметр | Обязательна | Умолчание | Смысл |
|---|:-:|---|---|
| `DB_PASSWORD` → `spring.datasource.password` | **да** | — | пароль PostgreSQL (задаётся при первом создании тома) |
| `DB_PORT` | нет | `6767` | хост-порт БД (только 127.0.0.1) для запуска вне Docker |
| `POSTGRES_DB`, `POSTGRES_USER` | нет | `library` | имя БД и пользователь |
| `JWT_SECRET` → `app.jwt.secret` | **да** | — | ключ HMAC SHA-256, ≥ 32 символов |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` → `app.admin.*` | **да** | — | администратор, создаётся при старте |
| `APP_PORT` | нет | `8080` | хост-порт приложения |
| `SPRING_PROFILES_ACTIVE` | нет | `dev` (локально), `prod` (контейнер) | профиль; задаётся настоящей переменной окружения, не через `.env` |
| `APP_STORAGE_DIR` → `app.storage.dir` | нет | `./storage`, в контейнере `/app/storage` | обложки и отчёты |
| `APP_OVERDUE_CRON` → `app.reports.overdue-cron` | нет | `0 0 8 * * *` | отчёт о просрочках (cron Spring) |
| `APP_DUE_SOON_CRON` → `app.notifications.due-soon-cron` | нет | `0 0 9 * * *` | напоминания читателям |
| **`APP_RESERVATION_EXPIRY_CRON`** → `app.reservations.expiry-cron` (ЛР 10) | нет | `0 0 1 * * *` | снятие истёкших закреплений броней |
| `DEMO_PASSWORD` → `app.demo.password` | **да** в профиле `demo` | — | пароль публичных демо-учёток живого стенда |
| `APP_DEMO_RESTORE_CRON` → `app.demo.restore-cron` | нет | `0 0 3 * * *` | ночное восстановление демо-состояния (профиль `demo`) |
| **`app.reservations.hold-days`** (ЛР 10) | — | `3` | срок закрепления: день возврата и ещё `hold-days − 1` дней (1–30) |
| **`TZ`** (ЛР 10, Compose) | нет | `Asia/Bishkek` | часовой пояс приложения в контейнере: «сегодня» для выдач, сроков и штрафов |
| `APP_OPENLIBRARY_BASE_URL` → `app.openlibrary.base-url` | нет | `https://openlibrary.org` | адрес Open Library |
| `APP_OPENLIBRARY_RETRY_DELAY` → `app.openlibrary.retry-delay` | нет | `500ms` | первая задержка повтора |
| `PROMETHEUS_PORT`, `GRAFANA_PORT` | нет | `9090`, `3000` | хост-порты (только 127.0.0.1) |
| `GRAFANA_ADMIN_USER` | нет | `admin` | вход в Grafana |
| `GRAFANA_ADMIN_PASSWORD` | **да** (Compose) | — | пароль Grafana |
| `app.jwt.access-ttl` / `refresh-ttl` | — | `15m` / `7d` | время жизни токенов |
| `app.openlibrary.connect-timeout` / `read-timeout` / `cache-ttl` / `batch-timeout` | — | `2s` / `3s` / `10m` / `5s` | Open Library |
| `management.server.port` (prod) | — | `9091` | порт Actuator, на хост не публикуется |
| `server.shutdown` / `spring.lifecycle.timeout-per-shutdown-phase` | — | `graceful` / `20s` | корректная остановка |
| `logging.structured.format.console` (prod) | — | `ecs` | JSON-журнал |
| `spring.servlet.multipart.max-file-size` / `max-request-size` | — | `2MB` / `3MB` | предел загрузки (больше — 413) |

Все параметры `app.*` проверяются при старте (`AppProperties`): неверное значение — приложение не
стартует и пишет имя параметра и причину. Значения секретов в документации не приводятся.

**Профиль `demo`** (только живой стенд, `SPRING_PROFILES_ACTIVE=prod,demo`): `DemoDataInitializer` создаёт учётки `librarian`, `reader`, `reader2` и книгу «Чистый код» (1 экземпляр, выдан `reader2`), на странице входа показывает учётки; каждую ночь восстанавливает это состояние (выдача с подходящим сроком возвращается заранее, без штрафа). Локально и в Compose не включается.

**Профили.** `dev` (по умолчанию): SQL в журнал, DEBUG для `kg.course.library`, Swagger, шаблоны без
кэша, Actuator на 8080. `prod` (контейнер): без SQL, INFO, без Swagger и `/v3/api-docs`, JSON-журнал,
Actuator на 9091 с `prometheus`. Профиль prod предназначен только для контейнера: вне Docker порт 9091
слушал бы все интерфейсы.

## Адреса

| Что | Адрес |
|---|---|
| Веб-интерфейс | <http://localhost:8080/books> (вход — <http://localhost:8080/login>) |
| REST API | `http://localhost:8080/api/...` |
| Swagger UI / OpenAPI (только dev) | <http://localhost:8080/swagger-ui.html>, <http://localhost:8080/v3/api-docs> |
| Actuator (prod, внутри сети Compose) | `docker compose exec -T app wget -qO- localhost:9091/actuator/health` (`/health/liveness`, `/health/readiness`, `/info`, `/metrics`, `/prometheus`) |
| Actuator (dev) | <http://localhost:8080/actuator/health> |
| Prometheus | <http://localhost:9090> (цели — `/targets`) |
| Grafana | <http://localhost:3000> → Dashboards → Библиотека → «Библиотека — ЛР 9» |
| WebSocket (STOMP) | `ws://localhost:8080/ws`: `/topic/loans`, `/user/queue/notifications` |
| Обложка книги | `http://localhost:8080/api/books/{isbn}/cover` (`?size=small`) |
| Внешний сервис | `https://openlibrary.org/isbn/{isbn}.json` |

## Роли и права доступа

| Запрос | Аноним | READER | LIBRARIAN | ADMIN |
|---|:-:|:-:|:-:|:-:|
| `POST /api/auth/register`, `/login`, `/refresh` | ✅ | ✅ | ✅ | ✅ |
| `POST /api/auth/logout` | 401 | ✅ | ✅ | ✅ |
| Swagger UI, `/v3/api-docs/**` (dev) | ✅ | ✅ | ✅ | ✅ |
| `GET /api/books/**` (в т. ч. `…/details`, `…/cover`) | ✅ | ✅ | ✅ | ✅ |
| `POST /api/books/details/batch` | ✅ | ✅ | ✅ | ✅ |
| `POST/PUT/DELETE /api/books/**` (в т. ч. обложки, импорт) | 401 | 403 | ✅ | ✅ |
| `/api/readers/**` | 401 | 403 | ✅ | ✅ |
| `GET /api/loans/{id}` | 401 | только своя | ✅ | ✅ |
| остальные `/api/loans/**`, `/api/reports/**` | 401 | 403 | ✅ | ✅ |
| `/api/admin/**`, `/api/persons/**` | 401 | 403 | 403 | ✅ |
| `/api/me/**` (в т. ч. **ЛР 10:** `/api/me/reservations`, `/api/me/fines`) | 401 | ✅ | 403 | 403 |
| **ЛР 10:** `/api/reservations/**` (очереди броней) | 401 | 403 | ✅ | ✅ |
| **ЛР 10:** `/api/fines/**` (список, оплата), `/api/reports/fines` | 401 | 403 | ✅ | ✅ |
| **ЛР 10:** `/api/admin/audit` | 401 | 403 | 403 | ✅ |
| **ЛР 9:** `/actuator/health`, `/actuator/health/**` | ✅ статус | ✅ статус | ✅ статус | ✅ + детали |
| **ЛР 9:** `/actuator/info`, `/actuator/metrics/**` | 401 | 403 | 403 | ✅ |
| **ЛР 9:** `/actuator/prometheus` на порту управления 9091 | ✅ | ✅ | ✅ | ✅ |
| остальные пути | 401 | ✅ (404, если пути нет) | ✅ | ✅ |

**Учётные записи для демонстрации.** На пустой БД готовых учёток нет, их создаёт скрипт
`docs/lab10/demo.sh` (суффикс задаётся переменной `SUFFIX`, по умолчанию — 4 цифры времени):

| Учётная запись | Роль | Пароль | Откуда |
|---|---|---|---|
| значение `ADMIN_USERNAME` (в `.env.example` — `admin`) | ADMIN | из `ADMIN_PASSWORD` в `.env` (в документации не приводится) | создаётся при старте |
| `librarian<SUFFIX>` | LIBRARIAN | `Demo12345` | `POST /api/admin/librarians` |
| `alice<SUFFIX>` (STUDENT) | READER | `Demo12345` | `POST /api/auth/register` |
| `bob<SUFFIX>` (GUEST) | READER | `Demo12345` | `POST /api/auth/register` |

Читатели R-00001…R-00003 из начальных данных (V2) учётных записей не имеют.

На живом стенде (Render, профиль `demo`) учётки уже есть: `librarian`, `reader`, `reader2`, пароль `Demo12345`.

**Как получить токен:**

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d "{\"username\":\"$ADMIN_USERNAME\",\"password\":\"$ADMIN_PASSWORD\"}" | jq -r .accessToken)
curl localhost:8080/api/readers -H "Authorization: Bearer $TOKEN"
docker compose exec -T app wget -qO- --header "Authorization: Bearer $TOKEN" localhost:9091/actuator/info
```

**Веб-страницы.** Без входа защищённая страница перенаправляет на `/login`, без прав — страница 403.

| Страница | Аноним | READER | LIBRARIAN | ADMIN |
|---|:-:|:-:|:-:|:-:|
| `/login`, `/books`, `/books/{isbn}` | ✅ | ✅ | ✅ | ✅ |
| **ЛР 10:** `/register` (регистрация читателя, ссылка со страницы входа) | ✅ | → `/books` | → `/books` | → `/books` |
| `/books/new`, `/books/{isbn}/edit`, удаление | → вход | 403 | ✅ | ✅ |
| `/loans` (ЛР 10: + неоплаченные штрафы, «Отметить оплату»), `/reports` (+ штрафы по месяцам) | → вход | 403 | ✅ | ✅ |
| `/me/loans` (ЛР 10: + «Мои штрафы», «Мои брони», отмена брони) | → вход | ✅ | 403 | 403 |
| **ЛР 10:** кнопка «Забронировать» на `/books/{isbn}` (`POST /books/{isbn}/reserve`) | — | ✅ | — | — |
| **ЛР 10:** `/admin/audit` (журнал действий, пункт меню «Журнал») | → вход | 403 | 403 | ✅ |
| `/ws`: `/topic/loans` / `/user/queue/notifications` | → вход | — / ✅ | ✅ / — | ✅ / — |

## API


| Метод | Путь | Роль | Тело | Успех | Ошибки |
|---|---|---|---|---|---|
| POST | `/api/auth/register` | все | `username, password, fullName, category` | 201 | 400, 409 |
| POST | `/api/auth/login` | все | `username, password` | 200 | 400, 401 |
| POST | `/api/auth/refresh` | все | `refreshToken` | 200 | 400, 401 |
| POST | `/api/auth/logout` | вошедший | — | 204 | 401 |
| POST | `/api/admin/librarians` | ADMIN | `username, password` | 201 | 400, 401, 403, 409 |
| GET | `/api/me` | READER | — | 200 | 401, 403 |
| GET | `/api/me/loans` | READER | — | 200 | 401, 403 |
| **GET** | **`/api/me/reservations`** (ЛР 10) | READER | — | 200 | 401, 403 |
| **POST** | **`/api/me/reservations`** (ЛР 10) | READER | `isbn` | 201 | 400, 401, 403, 404, 409 |
| **DELETE** | **`/api/me/reservations/{id}`** (ЛР 10) | READER | — | 200 (`CANCELLED`) | 401, 403, 404, 409 |
| **GET** | **`/api/me/fines`** (ЛР 10) | READER | — | 200 | 401, 403 |
| **GET** | **`/api/reservations?isbn=`** (ЛР 10) | LIBRARIAN, ADMIN | — | 200 | 401, 403, 404 |
| **GET** | **`/api/fines?cardNumber&unpaid`** (ЛР 10) | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| **POST** | **`/api/fines/{id}/pay`** (ЛР 10) | LIBRARIAN, ADMIN | — | 200 | 401, 403, 404, 409 |
| **GET** | **`/api/reports/fines?year=`** (ЛР 10) | LIBRARIAN, ADMIN | — | 200 | 400, 401, 403 |
| **GET** | **`/api/admin/audit?username&action&from&to&page&size`** (ЛР 10) | ADMIN | — | 200 | 400, 401, 403 |
| GET | `/api/books?q&page&size&sort` | все | — | 200 | 400 |
| GET | `/api/books/search?title&author&yearFrom&yearTo&available` | все | — | 200 | 400 |
| GET | `/api/books/{isbn}` | все | — | 200 | 400, 404 |
| POST | `/api/books` | LIBRARIAN, ADMIN | `isbn, title, authors[], year, copies` | 201 | 400, 401, 403, 409 |
| PUT | `/api/books/{isbn}` | LIBRARIAN, ADMIN | `title, year, copies, version` | 200 | 400, 401, 403, 404, 409 |
| DELETE | `/api/books/{isbn}` | LIBRARIAN, ADMIN | — | 204 | 401, 403, 404, 409 (активные выдачи или, с ЛР 10, брони) |
| **GET** | **`/api/books/{isbn}/details`** | все | — | 200 | 400, 404, 502, 504 |
| **POST** | **`/api/books/details/batch`** | все | `isbns[]` (1–20) | 200 | 400 |
| **PUT** | **`/api/books/{isbn}/cover`** | LIBRARIAN, ADMIN | multipart, поле `file` | 204 | 400, 401, 403, 404, 413, 415 |
| **GET** | **`/api/books/{isbn}/cover?size=small`** | все | — | 200 | 400, 404 |
| **DELETE** | **`/api/books/{isbn}/cover`** | LIBRARIAN, ADMIN | — | 204 | 401, 403, 404 |
| **POST** | **`/api/books/import`** | LIBRARIAN, ADMIN | multipart, поле `file` (CSV) | 200 | 401, 403, 415 |
| GET | `/api/readers` | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| GET | `/api/readers/{cardNumber}` | LIBRARIAN, ADMIN | — | 200 | 401, 403, 404 |
| POST | `/api/readers` | LIBRARIAN, ADMIN | `cardNumber, fullName, category` | 201 | 400, 401, 403, 409 |
| GET | `/api/readers/{cardNumber}/loans` | LIBRARIAN, ADMIN | — | 200 | 401, 403, 404 |
| GET | `/api/loans?cardNumber&status&from&to&page&size` | LIBRARIAN, ADMIN | — | 200 | 400, 401, 403 |
| GET | `/api/loans/{id}` | LIBRARIAN, ADMIN, владелец | — | 200 | 401, 403, 404 |
| POST | `/api/loans` | LIBRARIAN, ADMIN | `cardNumber, isbn` | 201 | 400, 401, 403, 404, 409 |
| POST | `/api/loans/batch` | LIBRARIAN, ADMIN | `cardNumber, isbns[]` | 201 | 400, 401, 403, 404, 409 |
| POST | `/api/loans/{id}/return` | LIBRARIAN, ADMIN | — | 200 | 401, 403, 404, 409 |
| GET | `/api/reports/top?n=5` | LIBRARIAN, ADMIN | — | 200 | 400, 401, 403 |
| GET | `/api/reports/by-category` | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| GET | `/api/reports/authors` | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| **GET** | **`/api/reports/views`** | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| **GET** | **`/api/reports/files`** | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| **GET** | **`/api/reports/files/{name}`** | LIBRARIAN, ADMIN | — | 200 (attachment) | 400, 401, 403, 404 |
| GET | `/api/persons?page&size` | ADMIN | — | 200 | 401, 403 |
| GET | `/api/persons/{id}` | ADMIN | — | 200 | 401, 403, 404 |
| POST | `/api/persons` | ADMIN | `name, age, inn` | 201 | 400, 401, 403, 409 |
| PUT | `/api/persons/{id}` | ADMIN | `name, age` | 200 | 400, 401, 403, 404 |
| DELETE | `/api/persons/{id}` | ADMIN | — | 204 | 401, 403, 404 |
| **GET** | **`/actuator/health`**, `/health/liveness`, `/health/readiness` (ЛР 9) | все (детали — ADMIN) | — | 200 | 503 (DOWN) |
| **GET** | **`/actuator/info`** (ЛР 9) | ADMIN | — | 200 | 401, 403 |
| **GET** | **`/actuator/metrics`, `/actuator/metrics/{name}?tag=k:v`** (ЛР 9) | ADMIN | — | 200 | 401, 403, 404 |
| **GET** | **`/actuator/prometheus`** (ЛР 9, порт 9091) | все на порту управления | — | 200 | 401 на основном порту |

Каждый ответ содержит заголовок `X-Request-Id`. Основные сценарии ЛР 10 (ответы сняты с контейнера
2026-12-08, порт 8090 на машине автора; токены получены входом `POST /api/auth/login`):

```bash
B=http://localhost:8080          # APP_PORT из .env
# 1. Читатель бронирует книгу без свободных экземпляров → 201
curl -s -X POST $B/api/me/reservations -H "Authorization: Bearer $BOB" -H 'Content-Type: application/json' -d '{"isbn":"9780134685991"}'
# {"id":1,"isbn":"9780134685991","title":"Effective Java","cardNumber":"R-00005","readerName":"Боб Демо","status":"WAITING","createdAt":"2026-12-07T21:19:17.224311965Z","heldUntil":null,"position":1}

# 2. Возврат книги другим читателем → у брони статус HELD, читателю уходит уведомление
curl -s -X POST $B/api/loans/1/return -H "Authorization: Bearer $LIB"
curl -s $B/api/me/reservations -H "Authorization: Bearer $BOB"
# [{"id":1,…,"status":"HELD",…,"heldUntil":"2026-12-09","position":null}]   (день возврата + 2)

# 3. Закреплённый экземпляр другому читателю не выдаётся → 409
curl -s -X POST $B/api/loans -H "Authorization: Bearer $LIB" -H 'Content-Type: application/json' -d '{"cardNumber":"R-00004","isbn":"9780134685991"}'
# {"detail":"Свободные экземпляры книги «Effective Java» закреплены за читателями из очереди броней","instance":"/api/loans","status":409,"title":"Conflict","requestId":"…"}

# 4. Штраф после возврата с просрочкой (11 дней × 5,00 сом)
curl -s $B/api/me/fines -H "Authorization: Bearer $ALICE"
# [{"id":1,"loanId":3,"cardNumber":"R-00004","isbn":"9780134685991","title":"Effective Java","daysOverdue":11,"amount":55.00,"accruedOn":"2026-12-07","paidOn":null,"paid":false}]

# 5. Шестое правило → 409
curl -s -X POST $B/api/loans -H "Authorization: Bearer $LIB" -H 'Content-Type: application/json' -d '{"cardNumber":"R-00004","isbn":"9780134685991"}'
# {"detail":"У читателя R-00004 есть неоплаченные штрафы — выдача невозможна до оплаты","instance":"/api/loans","status":409,"title":"Conflict","requestId":"…"}

# 6. Оплата библиотекарем → 200 (читателю — 403, повторно — 409)
curl -s -X POST $B/api/fines/1/pay -H "Authorization: Bearer $LIB"
# {"id":1,…,"amount":55.00,"accruedOn":"2026-12-07","paidOn":"2026-12-07","paid":true}

# 7. Отчёт по штрафам за год
curl -s "$B/api/reports/fines?year=2026" -H "Authorization: Bearer $LIB"
# {"year":2026,"months":[{"month":1,"accrued":0.00,"paid":0.00},…,{"month":12,"accrued":55.00,"paid":55.00}],"totalAccrued":55.00,"totalPaid":55.00}

# 8. Журнал действий (только ADMIN)
curl -s "$B/api/admin/audit?action=FINE_PAID" -H "Authorization: Bearer $ADMIN"
# {"content":[{"id":11,"createdAt":"2026-12-07T21:19:17.885840Z","username":"librarian1","action":"FINE_PAID","entityType":"FINE","entityId":"1","description":"Оплачен штраф 55.00 сом, читатель R-00004, книга «Effective Java»"}],"page":0,"size":20,"totalElements":1,"totalPages":1}

# 9. Метрика отказов из-за штрафов (Actuator, порт управления)
docker compose exec -T app wget -qO- --header "Authorization: Bearer $ADMIN" "localhost:9091/actuator/metrics/library.loans.rejected?tag=reason:unpaid_fines"
# {"availableTags":[],"description":"Количество отказов в выдаче","measurements":[{"statistic":"COUNT","value":1.0}],"name":"library.loans.rejected"}
```

Все эндпоинты с полными ответами (заголовки и тела, включая ошибки), Actuator, веб-страницы —
[`docs/lab10/API_EXAMPLES.md`](docs/lab10/API_EXAMPLES.md); примеры ЛР 9 (журнал, `X-Request-Id`,
Prometheus) — там же, разделы 15–17.

## Формат ошибок

Ошибки — `application/problem+json` (RFC 9457); с ЛР 9 у каждой есть `requestId` (совпадает с
заголовком `X-Request-Id` и полем `requestId` в журнале):

```json
{"detail":"Книга с ISBN 9780000000002 не найдена в каталоге","instance":"/api/books/9780000000002","status":404,"title":"Not Found","requestId":"demo-lab9-001"}
```

| Исключение | Код |
|---|---|
| `MethodArgumentNotValidException` (`@Valid`), `IllegalArgumentException` (неверный ISBN, номер билета, имя файла отчёта вне каталога, год отчёта вне 2000–2100, период журнала), `InvalidSortException`, нечитаемый JSON, **нет или неверный параметр запроса** (ЛР 10: по-русски, с `requestId`) | 400 |
| `AuthenticationException`: нет токена, истёк, чужая подпись, неверный вход, недействительный refresh (+ `WWW-Authenticate: Bearer`) | 401 |
| `AccessDeniedException`: не та роль, `@PreAuthorize` отказал | 403 |
| `NotFoundException` (в т. ч. нет обложки, нет файла отчёта, Open Library не знает книгу) | 404 |
| `BookUnavailableException` (нет экземпляров, в т. ч. закреплены за бронями), `LimitExceededException`, `OverdueException`, **`UnpaidFinesException`** (ЛР 10, правило 6), **`ReservationException`** (ЛР 10: есть свободные, повтор, > 3), `IllegalStateException` (повторная оплата, книга с бронями), `ObjectOptimisticLockingFailureException` (конфликт версии, в т. ч. двойной возврат), `DataIntegrityViolationException` | 409 |
| `MaxUploadSizeExceededException` — файл больше 2 МБ (ЛР 7) | 413 |
| `UnsupportedFileTypeException` — не PNG/JPEG по содержимому (ЛР 7); запрос не `multipart/form-data` | 415 |
| `ExternalServiceException` — Open Library ответил 5xx/неожиданно или недоступен (ЛР 7) | 502 |
| `ExternalServiceTimeoutException` — Open Library не ответил вовремя (ЛР 7) | 504 |
| любое другое (текст не раскрывается) | 500 |

Исключение из правила: запросы с `..` или закодированными `/` и `.` в пути отклоняются до
контроллера firewall'ом Spring Security и Tomcat — тоже 400, но тело не ProblemDetail
(подробности — `docs/lab7/LAB7_COMPLETE_GUIDE.md`, глава 7.5).

## Тесты

```bash
./mvnw clean verify     # компиляция с -Xlint:all (ошибка при предупреждении), тесты, JaCoCo, порог 70 % строк
```

| Класс | Вид | Тестов | Что проверяет |
|---|---|---:|---|
| **`ReservationServiceTest`** (ЛР 10) | unit + Mockito | 16 | правила брони (свободные, повтор, > 3, на руках), закрепление первого + событие, отмена, истечение, место в очереди, запрещённые переходы |
| **`ReservationIntegrationTest`** (ЛР 10) | `@SpringBootTest` + MockMvc + Testcontainers | 3 | «возврат → закрепление → уведомление только держателю → 409 другому → выдача держателю», истечение, отмена, роли, `available`, удаление книги с бронями |
| **`FineServiceTest`** (ЛР 10) | unit + Mockito, `@ParameterizedTest` | 12 | ставки категорий, начисление, оплата, 404, повторная, фильтры |
| **`FineIntegrationTest`** (ЛР 10) | `@SpringBootTest` + Testcontainers | 2 | возврат с просрочкой → штраф → 409 → оплата → выдача; отчёт по месяцам; возврат в срок |
| **`AuditIntegrationTest`** (ЛР 10) | `@SpringBootTest` + Testcontainers | 1 | все действия и авторы записей, **откат пакетной выдачи — записей нет**, фильтры, 400/403, страница |
| `AppPropertiesTest` (ЛР 9) | `ApplicationContextRunner` | 6 | связывание всех `app.*`, отказ при пустом/коротком секрете, пустом пароле, неверном cron, URL, тайм-ауте; секреты не в `toString` и не в сообщении |
| `ProfilesIntegrationTest` (ЛР 9) | 2 контекста + Testcontainers | 2 | dev: SQL, DEBUG, Swagger 200, graceful 20 с; prod: без SQL, INFO, ECS, Swagger 404 |
| `OperationsIntegrationTest` (ЛР 9) | `@SpringBootTest` + MockMvc + Testcontainers | 15 | health с деталями и без, readiness без Open Library, info, отказы в ProblemDetail, метрики через REST, `X-Request-Id`, requestId в 400/401/403/404, строка журнала, секреты не пишутся |
| `ManagementPortIntegrationTest` (ЛР 9) | `RANDOM_PORT`, `management.server.port=0` | 5 | Actuator только на порту управления, правила безопасности там же, prometheus без токена только там |
| `OpenLibraryHealthIndicatorTest` (ЛР 9) | unit + `MockRestServiceServer` | 5 | UP/DOWN, время ответа, кэш 30 с |
| `LoanMetricsTest` (ЛР 9) | unit + `SimpleMeterRegistry` | 6 | счётчики с нулём, после commit, откат не считается, отказы, Gauge |
| `OpenLibraryClientTest` | unit + `MockRestServiceServer` | 8 | разбор ответа, 404, 503, тайм-аут, отказ соединения; Timer с `outcome` (ЛР 9) |
| `OpenLibraryCacheTest` | `@SpringJUnitConfig` + Caffeine | 1 | повтор и повторный 404 — из кэша |
| `OpenLibraryRetryTest` | `@SpringJUnitConfig` + `@EnableResilientMethods` | 6 | число попыток: успех, 404, 503×3, 503-502-200, тайм-аут, 400 |
| `BookDetailsServiceTest` | unit + Mockito | 4 | параллельно vs последовательно, отказ и тайм-аут одного ISBN; перенос MDC (ЛР 9) |
| `BookDetailsControllerTest` | `@WebMvcTest` | 7 | 200/404/502/504, пакет без токена, валидация |
| `ViewCounterRaceTest` | unit, 50 потоков | 3 | гонка `HashMap` (< 1000), `ConcurrentHashMap` (= 1000) |
| `LastCopyRaceTest` | `@SpringBootTest` + Testcontainers | 2 | ≤ 1 выдачи последнего экземпляра (10 раундов); ЛР 10: двойной возврат — один штраф и одна запись журнала |
| `CoverServiceTest` | unit | 3 | сигнатуры PNG/JPEG |
| `CoverThumbnailerTest` | unit | 4 | масштабирование 200 px, испорченный файл |
| `BookFilesIntegrationTest` | `@SpringBootTest(RANDOM_PORT)` + Testcontainers | 8 | обложки, 415, 404, 413 на Tomcat, импорт, миниатюра в фоне |
| `OverdueReportServiceTest` | unit + `@TempDir` | 9 | формат отчёта, список, 6 вариантов обхода каталогов |
| `ReportFilesControllerTest` | `@WebMvcTest` | 4 | список и скачивание, обход, 404 |
| `SecurityMatrixTest` | `@ParameterizedTest` + `@CsvSource` | 91 | матрица «роль — эндпоинт — код» (ЛР 10: + журнал, штрафы, брони) |
| `AuthIntegrationTest` | `@SpringBootTest` + настоящие JWT | 22 | вход, токены, 401/403, владелец выдачи, refresh/logout |
| `LibraryServiceTest` | unit + Mockito | 18 | шесть правил выдачи, возврат, правка и удаление книги с учётом броней (ЛР 10), метрики |
| `BookControllerTest` | `@WebMvcTest` | 10 | контроллер книг, ProblemDetail |
| `RepositoryTest` | `@DataJpaTest` + Testcontainers | 20 | репозитории, миграции V1–V11 |
| `LibraryApiIntegrationTest` | `@SpringBootTest` + Testcontainers | 24 | сценарии REST ЛР 3–5 |
| `EntitiesValidationTest` | unit | 20 | инварианты сущностей |
| `WebPagesIntegrationTest` | `@SpringBootTest` + MockMvc + Testcontainers | 29 | каталог, HTMX-фрагменты, формы, PRG, конфликт версий, выдачи, «Мои книги», отчёты, напоминание; ЛР 10: штрафы на страницах, «Отметить оплату», веб-регистрация (успех, ошибки полей, занятое имя, CSRF) |
| `WebSecurityIntegrationTest` | `@SpringBootTest(RANDOM_PORT)` | 9 | вход через форму, сессия, CSRF, меню по ролям, страницы 403/404, API без сессии |
| `WebSocketIntegrationTest` | `@SpringBootTest(RANDOM_PORT)` + STOMP-клиент | 4 | `/topic/loans` после фиксации, читателю тема закрыта, личная очередь только владельцу, `/ws` без входа |
| `DueSoonNotifierTest` | unit + Mockito | 1 | напоминание только читателю с учётной записью |
| `JwtRolesConverterTest`, `AdminInitializerTest` | unit | 1 + 3 | роли в JWT, администратор при старте |
| `BookCsvImporterTest` | unit | 1 | разбор CSV формата ЛР 2 (перенесён из тестов ЛР 1–2) |
| `DemoDataInitializerIntegrationTest` | `@SpringBootTest` + профиль `demo` + Testcontainers | 2 | демо-учётки и выданная книга при старте, блок на странице входа, настоящий вход `reader` и бронь, повторное восстановление без дублей, досрочный возврат без штрафа |
| **Итого** | | **387** | |

Покрытие (JaCoCo): строки **91,0 %**, ветви 76,6 %; порог ЛР 10 — **70 % строк** (и 60 % инструкций и
ветвей). По пакетам: `entity` 90,8 %, `repository` 99,1 %, `service` 91,9 %, `web` 88,4 % строк. Отчёт: `target/site/jacoco/index.html`. Open Library в тестах не вызывается
(`MockRestServiceServer`, `@MockitoBean`); в surefire заданы тестовые `JWT_SECRET`, `ADMIN_*`, `DB_PASSWORD`.

## Сценарий проверки лабы (демонстрация)

> Как объяснить преподавателю, что сделано и как это работает, — в [`docs/lab10/LAB10_DEFENSE.md`](docs/lab10/LAB10_DEFENSE.md).

Это задание 6 методички. Нужен Docker, время — 5–10 минут, команды выполняются в папке проекта.
Подробная таблица «шаг → команда → ожидаемый результат» — в главе 9 руководства
[`docs/lab10/LAB10_COMPLETE_GUIDE.md`](docs/lab10/LAB10_COMPLETE_GUIDE.md). Реальные ответы — в
[`docs/lab10/API_EXAMPLES.md`](docs/lab10/API_EXAMPLES.md), разделы 22–25.

1. **Пустая БД.**
   ```bash
   cp .env.example .env   # заполнить секреты
   docker compose up --build -d
   docker compose ps
   ```
   Ожидается: `db` и `app` в состоянии `(healthy)`. Если стек уже запускался, для пустой БД возьмите другое имя проекта Compose: `COMPOSE_PROJECT_NAME=library-demo docker compose up --build -d`.
2. **Весь REST-сценарий одной командой:** `bash docs/lab10/demo.sh`. Скрипт выполняет шаги 3–7 и печатает код и тело каждого ответа. На шаге с возвратом он ждёт Enter, чтобы вы успели открыть браузер (шаг 5).
3. **Регистрация и вход.** Регистрируются читатели `alice…` и `bob…` (201), администратор входит и создаёт библиотекаря (201), библиотекарь входит. В браузере то же самое делается так: «Регистрация» → форма → вход с номером билета (раздел «Скриншоты интерфейса»).
4. **Книга с обложкой и Open Library.** Ожидается:
   - `POST /api/books` — 201;
   - `PUT …/cover` — 204, затем `GET …/cover` — 200 `image/png`;
   - `GET /api/books/9780134685991/details` — 200 со сведениями. Если Open Library недоступна, будет 502 ProblemDetail.
5. **Бронь и уведомление.**
   - Книга выдана alice (201), выдача bob — 409 «Нет свободных экземпляров», bob бронирует (201, `WAITING`).
   - В браузере откройте `http://localhost:8080/login`, войдите как bob и перейдите на «Мои книги», затем нажмите Enter в терминале.
   - Возврат книги → у bob **сразу всплывает** «Книга «Effective Java» закреплена за вами до … включительно».
   - Выдача alice — 409 «закреплены за читателями из очереди броней», выдача bob — 201.
6. **Штраф.**
   - Возврат просроченной выдачи → `GET /api/me/fines` показывает `daysOverdue: 11`, `amount: 55.00`.
   - Выдача — 409 «есть неоплаченные штрафы».
   - Оплата: читатель получает 403, библиотекарь — 200. После этого выдача снова проходит (201).
   - В браузере: «Мои книги» показывает штраф, «Выдачи» — кнопку «Отметить оплату».
7. **Отчёты, журнал, метрики, состояние.**
   - `GET /api/reports/fines?year=2026` — 12 месяцев с итогами.
   - `GET /api/admin/audit` — записи с пользователями (библиотекарю — 403). Браузер, вход администратора: «Журнал» с фильтрами.
   - `…/actuator/metrics/library.loans.rejected?tag=reason:unpaid_fines` — `1.0`.
   - `…/actuator/health/readiness` — `UP`, `…/actuator/info` — версия и время сборки.
   - Grafana: `http://localhost:3000`.
8. **Качество:** `./mvnw clean verify` → 387 тестов, `BUILD SUCCESS`, «All coverage checks have been met».

## Решение проблем

| Симптом | Причина и решение |
|---|---|
| `DB_PASSWORD не задан в .env` / `GRAFANA_ADMIN_PASSWORD не задан в .env` при `docker compose up` | заполните переменную в `.env` |
| `env file …/.env not found` | `cp .env.example .env` и заполнить |
| `APPLICATION FAILED TO START … Property: app.jwt.secret …` | `JWT_SECRET` пустой или короче 32 символов: `openssl rand -base64 48` |
| `Could not resolve placeholder 'DB_PASSWORD'` при `./mvnw spring-boot:run` | нет `.env` в рабочем каталоге или в нём нет `DB_PASSWORD` |
| `password authentication failed for user "library"` | том БД создан с другим паролем (пароль задаётся при первом создании тома): верните прежний `DB_PASSWORD` или (**удалит данные**) `docker compose down -v` |
| `Bind for 127.0.0.1:6767 failed: port is already allocated` | порт занят (например, контейнером ЛР 4–8): другой `DB_PORT` в `.env` |
| `app` долго `(health: starting)` / `unhealthy` | `docker compose logs app` — ошибка старта; healthcheck ждёт до 60 с + 5 × 10 с |
| `prometheus` не стартует: `dependency failed to start … is unhealthy` | сначала починить `app` (см. выше) |
| `/actuator/...` на 8080 → 404 | в prod Actuator на порту 9091 внутри сети: `docker compose exec -T app wget -qO- localhost:9091/actuator/health` |
| `/actuator/health` → 503 `DOWN` | Open Library недоступна (составляющая `openLibrary`), приложение исправно: смотрите `/actuator/health/readiness` |
| `/swagger-ui.html` → 404 в Docker | в prod Swagger выключен; запустите локально (dev) |
| В `.env` `SPRING_PROFILES_ACTIVE=prod`, а локально всё равно dev | Spring не берёт профиль из `.env`: `export SPRING_PROFILES_ACTIVE=prod` |
| `permission denied … /var/run/docker.sock` | `sudo usermod -aG docker $USER`, перелогиниться |
| Тесты: `Could not find a valid Docker environment` | Testcontainers не видит Docker: запустить Docker, проверить `docker ps` |
| `GET …/details` → 502 `Open Library недоступен` при локальном запуске | DNS хоста не разрешает `openlibrary.org` (в контейнере работает): `-Djdk.net.hosts.file` (см. `docs/lab7`) |
| 401 на всех запросах с токеном | токен истёк (15 мин) — новый `POST /api/auth/login` или `/api/auth/refresh` |
| `GET …/details` → 502 `Open Library недоступен: UnresolvedAddressException` в Docker | DNS-сервер хоста не разрешает `openlibrary.org` (SERVFAIL); проверить `resolvectl query openlibrary.org`; сменить DNS или показать 502 как обработку отказа внешнего сервиса |
| Даты выдач «вчерашние» | контейнер в UTC: в `.env` должен быть `TZ=Asia/Bishkek` (ЛР 10, есть в `.env.example`) |
| 409 «Свободные экземпляры … закреплены за читателями из очереди броней» | экземпляр ждёт держателя брони 3 дня; выдайте его держателю или дождитесь ночного снятия |
| `DELETE /api/books/{isbn}` → 409 «есть активные брони» | сначала читатели отменяют брони (или они выполняются/истекают) |
| Сборка падает `warnings found and -Werror specified` | ЛР 10: любое предупреждение компилятора — ошибка; исправьте место из вывода `[WARNING]` |
| `Rule violated for bundle library: lines covered ratio is …, but expected minimum is 0.70` | новый код без тестов: добавьте тесты |

## Документация

| Файл | О чём |
|---|---|
| [`docs/lab10/LAB10_DEFENSE.md`](docs/lab10/LAB10_DEFENSE.md) | **как защитить ЛР 10**: теория с нуля, как работает каждое задание по шагам, план показа, вопросы преподавателя с ответами |
| [`docs/lab10/HTMX_GUIDE.md`](docs/lab10/HTMX_GUIDE.md) | веб-интерфейс Thymeleaf + HTMX с нуля: теория, каждый атрибут `hx-*`, HTTP-запросы по шагам, CSRF, WebSocket, вопросы на защите |
| [`docs/lab10/LAB10_COMPLETE_GUIDE.md`](docs/lab10/LAB10_COMPLETE_GUIDE.md) | полное руководство ЛР 10: по главе на задание, решения, миграции, тесты, сценарий демонстрации, ограничения |
| [`docs/lab10/API_EXAMPLES.md`](docs/lab10/API_EXAMPLES.md) | все эндпоинты, Actuator, веб-страницы с реальными ответами (ЛР 10 — разделы 22–27) |
| [`docs/lab10/LAB10_ANSWERS.md`](docs/lab10/LAB10_ANSWERS.md) | ответы на 10 контрольных вопросов ЛР 10 |
| [`docs/lab10/demo.sh`](docs/lab10/demo.sh) | скрипт демонстрации через REST |
| [`docs/lab10/img/ws-hold-notification.jpg`](docs/lab10/img/ws-hold-notification.jpg) | снимок уведомления о закреплении брони |
| [`docs/lab10/img/screens/`](docs/lab10/img/screens/) | 14 скриншотов интерфейса (раздел «Скриншоты интерфейса») |
| [`docs/lab9/LAB9_COMPLETE_GUIDE.md`](docs/lab9/LAB9_COMPLETE_GUIDE.md) | полное руководство ЛР 9: по главе на задание, решения, замеры, тесты |
| [`docs/lab9/API_EXAMPLES.md`](docs/lab9/API_EXAMPLES.md) | все эндпоинты, Actuator, журнал и веб-страницы с реальными ответами |
| [`docs/lab9/LAB9_ANSWERS.md`](docs/lab9/LAB9_ANSWERS.md) | ответы на контрольные вопросы ЛР 9 |
| [`docs/lab9/LAB10_AGENT_HANDOFF.md`](docs/lab9/LAB10_AGENT_HANDOFF.md) | передача проекта в ЛР 10 |
| [`docs/lab8/LAB8_COMPLETE_GUIDE.md`](docs/lab8/LAB8_COMPLETE_GUIDE.md) | полное руководство ЛР 8: по главе на задание, решения, тесты |
| [`docs/lab8/API_EXAMPLES.md`](docs/lab8/API_EXAMPLES.md) | все эндпоинты и веб-страницы с реальными ответами |
| [`docs/lab8/LAB8_ANSWERS.md`](docs/lab8/LAB8_ANSWERS.md) | ответы на контрольные вопросы ЛР 8 |
| [`docs/lab8/LAB9_AGENT_HANDOFF.md`](docs/lab8/LAB9_AGENT_HANDOFF.md) | передача проекта в ЛР 9 |
| [`docs/lab7/LAB7_COMPLETE_GUIDE.md`](docs/lab7/LAB7_COMPLETE_GUIDE.md) | полное руководство ЛР 7: по главе на задание, построчный разбор, SQL, потоки, тесты, ограничения |
| [`docs/lab7/API_EXAMPLES.md`](docs/lab7/API_EXAMPLES.md) | все эндпоинты проекта с реальными ответами и права доступа |
| [`docs/lab7/LAB7_ANSWERS.md`](docs/lab7/LAB7_ANSWERS.md) | ответы на контрольные вопросы ЛР 7 |
| [`docs/lab7/LAB8_AGENT_HANDOFF.md`](docs/lab7/LAB8_AGENT_HANDOFF.md) | передача проекта в ЛР 8 |
| [`docs/lab6/LAB6_COMPLETE_GUIDE.md`](docs/lab6/LAB6_COMPLETE_GUIDE.md) | полное руководство ЛР 6 |
| [`docs/lab6/API_EXAMPLES.md`](docs/lab6/API_EXAMPLES.md) | примеры API ЛР 6 |
| [`docs/lab6/LAB6_ANSWERS.md`](docs/lab6/LAB6_ANSWERS.md) | ответы на контрольные вопросы ЛР 6 |
| [`docs/lab6/LAB7_AGENT_HANDOFF.md`](docs/lab6/LAB7_AGENT_HANDOFF.md) | передача проекта в ЛР 7 |
| [`docs/lab5/LAB5_COMPLETE_GUIDE.md`](docs/lab5/LAB5_COMPLETE_GUIDE.md) | полное руководство ЛР 5 |
| [`docs/lab5/10_ЗАДАНИЙ_ЛАБА5_С_КОДОМ_И_ОБЪЯСНЕНИЕМ.md`](docs/lab5/10_ЗАДАНИЙ_ЛАБА5_С_КОДОМ_И_ОБЪЯСНЕНИЕМ.md) | задания ЛР 5 с кодом |
| [`docs/lab5/ВСЕ_ЗАДАНИЯ_ЛАБА5_КУДА_ПИСАТЬ_КОД.md`](docs/lab5/ВСЕ_ЗАДАНИЯ_ЛАБА5_КУДА_ПИСАТЬ_КОД.md) | где в коде каждое задание ЛР 5 |
| [`docs/lab5/КАК_ПИСАТЬ_КОД_ЛАБА5_SPRING_BOOT.md`](docs/lab5/КАК_ПИСАТЬ_КОД_ЛАБА5_SPRING_BOOT.md) | как писать код ЛР 5 |
| [`docs/lab5/ГАЙД_КУДА_ПИСАТЬ_КОД.md`](docs/lab5/ГАЙД_КУДА_ПИСАТЬ_КОД.md) | общий гайд по слоям проекта |
| [`docs/lab4/LAB4_COMPLETE_GUIDE.md`](docs/lab4/LAB4_COMPLETE_GUIDE.md) (+ PDF) | полное руководство ЛР 4 |
| [`docs/lab4/LAB5_AGENT_HANDOFF.md`](docs/lab4/LAB5_AGENT_HANDOFF.md) | передача проекта в ЛР 5 |
| [`docs/lab3/LAB3_COMPLETE_GUIDE.md`](docs/lab3/LAB3_COMPLETE_GUIDE.md) (+ PDF) | полное руководство ЛР 3 |
| [`docs/lab3/API_EXAMPLES.md`](docs/lab3/API_EXAMPLES.md) | примеры API ЛР 3 |
| [`docs/lab3/LAB4_AGENT_HANDOFF.md`](docs/lab3/LAB4_AGENT_HANDOFF.md) | передача проекта в ЛР 4 |

## Релизы и темы репозитория

- **Релизы:**
  - [`v10.1`](https://github.com/Atambek07/JAVA_LAB_10/releases/tag/v10.1) — последняя, сдаваемая версия: добавлена регистрация читателя через веб.
  - [`v10.0`](https://github.com/Atambek07/JAVA_LAB_10/releases/tag/v10.0) — итоговый проект ЛР 10.

  В описании каждого релиза — что в него вошло, как запустить и проверить. Архив исходников прикладывает GitHub.
- **Темы (topics):** `java`, `java-21`, `spring-boot`, `spring-security`, `spring-data-jpa`, `jwt`, `postgresql`,
  `flyway`, `thymeleaf`, `htmx`, `websocket`, `stomp`, `docker`, `docker-compose`, `testcontainers`, `jacoco`,
  `prometheus`, `grafana`, `library-management`, `university-project`.
- Репозитории прошлых лаб — в разделе «История лаб».

## История лаб

| ЛР | Тема | Репозиторий |
|---|---|---|
| 1–2 | Основы Java, классы и объекты; коллекции, исключения, Stream API, файлы | [`JAVA_LAB_2`](https://github.com/Atambek07/JAVA_LAB_2) |
| 3 | REST API на Spring Boot | [`JAVA_LAB_3`](https://github.com/Atambek07/JAVA_LAB_3) |
| 4 | PostgreSQL: SQL, JDBC и Spring Data JPA | [`JAVA_LAB_4`](https://github.com/Atambek07/JAVA_LAB_4) |
| 5 | Поиск, пагинация и тестирование | [`JAVA_LAB_5`](https://github.com/Atambek07/JAVA_LAB_5) |
| 6 | Spring Security и JWT | [`JAVA_LAB_6`](https://github.com/Atambek07/JAVA_LAB_6) |
| 7 | Внешние сервисы, многопоточность, файлы, фоновые задачи | [`JAVA_LAB_7`](https://github.com/Atambek07/JAVA_LAB_7) |
| 8 | Веб-интерфейс Thymeleaf + HTMX, WebSocket | [`JAVA_LAB_8`](https://github.com/Atambek07/JAVA_LAB_8) |
| 9 | Docker, Compose, профили, Actuator, метрики, журналирование | [`JAVA_LAB_9`](https://github.com/Atambek07/JAVA_LAB_9) |
| **10** | **Итоговый проект: бронирование, штрафы, журнал действий, качество, демонстрация** | [`JAVA_LAB_10`](https://github.com/Atambek07/JAVA_LAB_10) |

## Автор

Абдисаламов Атамбек
