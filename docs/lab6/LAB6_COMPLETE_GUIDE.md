# ЛР 6 — Spring Security и JWT: полное руководство

Проект «Библиотека» (`kg.course:library`), лабораторная работа № 6.
Папка: `~/Workspace/02_UNIVERSITY_LABS/01_Java_Course/LibraryProject_Lab6/library`.
Документ написан так, чтобы лабу можно было защитить, не открывая код.
Все примеры запросов и ответов полностью — в [`API_EXAMPLES.md`](API_EXAMPLES.md),
ответы на контрольные вопросы — в [`LAB6_ANSWERS.md`](LAB6_ANSWERS.md).

## Содержание

1. [Общая информация](#глава-1-общая-информация)
2. [Архитектура и ключевые решения](#глава-2-архитектура-и-ключевые-решения)
3. [Подготовка: конфликт таблицы users (миграция V5)](#глава-3-подготовка-конфликт-таблицы-users)
4. [Задание 1. Пользователи и роли](#глава-4-задание-1-пользователи-и-роли)
5. [Задание 2. Регистрация](#глава-5-задание-2-регистрация)
6. [Задание 3. Выпуск токенов](#глава-6-задание-3-выпуск-токенов)
7. [Задание 4. Правила доступа](#глава-7-задание-4-правила-доступа)
8. [Задание 5. Защита на уровне методов](#глава-8-задание-5-защита-на-уровне-методов)
9. [Задание 6. Ответы при отказе в доступе](#глава-9-задание-6-ответы-при-отказе-в-доступе)
10. [Задание 7. Документация API (Swagger)](#глава-10-задание-7-документация-api)
11. [Задание 8. Тестирование безопасности](#глава-11-задание-8-тестирование-безопасности)
12. [Дополнительное задание. Токены обновления](#глава-12-дополнительное-задание-токены-обновления)
13. [Миграции БД и схема после ЛР 6](#глава-13-миграции-бд-и-схема-после-лр-6)
14. [Конфигурация и переменные окружения](#глава-14-конфигурация-и-переменные-окружения)
15. [Тесты: полный список, прогон, покрытие](#глава-15-тесты)
16. [Запуск с нуля](#глава-16-запуск-с-нуля)
17. [Известные ограничения, проблемы и долги](#глава-17-известные-ограничения-и-долги)

> SQL-запросы в документе приведены в упрощённом виде: так их формирует Hibernate 7,
> но списки столбцов сокращены (`…`). Полный текст виден в логе при `spring.jpa.show-sql=true`.

---

## Глава 1. Общая информация

### 1.1. Тема и цель

**Тема:** безопасность веб-приложений — аутентификация и авторизация с Spring Security и JWT.

**Цель:** хранить пароли в защищённом виде (BCrypt), настроить Spring Security для REST API
без сессий, выпускать и проверять JWT, разграничить доступ на уровне URL и методов,
протестировать правила безопасности.

### 1.2. Что реализовано

| № | Требование методички | Где реализовано | Статус |
|---|---|---|---|
| 1 | зависимости security, oauth2-resource-server, security-test | `pom.xml` | ✅ |
| 1 | таблица `users` (id, username unique, password_hash, role, card_number FK, enabled) | `V6__auth_users.sql` (в методичке `V4__users.sql`, см. 2.3) | ✅ |
| 1 | сущность `User`, enum `Role`, `UserRepository.findByUsername` | `entity/User.java`, `entity/Role.java`, `repository/UserRepository.java` | ✅ |
| 1 | бин `PasswordEncoder` = `BCryptPasswordEncoder` | `config/SecurityConfig.passwordEncoder()` | ✅ |
| 1 | администратор при старте из `ADMIN_USERNAME`/`ADMIN_PASSWORD` | `service/AdminInitializer.java` | ✅ |
| 2 | `POST /api/auth/register`: читатель + READER в одной транзакции, автономер билета | `web/AuthController`, `service/AuthService.registerReader` | ✅ |
| 2 | пароль ≥ 8, буквы и цифры, иначе 400; занятое имя 409 | `web/RegisterRequest` (`@Pattern` + `@MaxUtf8Bytes(72)`), `AuthService.requireFreeUsername` | ✅ |
| 2 | `POST /api/admin/librarians` — только ADMIN | `web/AdminController`, `AuthService.createLibrarian` | ✅ |
| 3 | `POST /api/auth/login` → `accessToken`, `tokenType`, `expiresIn`; иначе 401 | `AuthController.login`, `AuthService.login` | ✅ |
| 3 | `AuthenticationManager` + `UserDetailsService` из БД | `SecurityConfig.authenticationManager`, `service/DbUserDetailsService` | ✅ |
| 3 | `NimbusJwtEncoder`, HS256, ключ из `JWT_SECRET` (≥ 32 байт) | `SecurityConfig.jwtSecretKey/jwtEncoder` | ✅ |
| 3 | claims `sub`, `roles`, `cardNumber`, `iat`, `exp`; TTL 15 мин в properties | `service/JwtService`, `app.jwt.access-ttl=15m` | ✅ |
| 3 | `JwtDecoder` (`withSecretKey`), `JwtAuthenticationConverter` roles → `ROLE_*` | `SecurityConfig.jwtDecoder/jwtAuthenticationConverter` | ✅ |
| 4 | `SecurityFilterChain`: STATELESS, CSRF off для `/api/**`, Bearer JWT, таблица правил | `SecurityConfig.apiSecurityFilterChain` | ✅ |
| 4 | `GET /api/me`, `GET /api/me/loans` — билет из токена | `web/MeController` | ✅ |
| 5 | `@EnableMethodSecurity`, `@PreAuthorize` на изменяющих методах `LibraryService` | `SecurityConfig`, `LibraryService` (7 методов) | ✅ |
| 5 | `GET /api/loans/{id}`: LIBRARIAN, ADMIN, владелец через `@loanSecurity.isOwner` | `web/LoanController.findById`, `service/LoanSecurity` | ✅ |
| 6 | `AuthenticationEntryPoint` (401), `AccessDeniedHandler` (403) в ProblemDetail | `SecurityConfig.problem*`, `ApiExceptionHandler` | ✅ |
| 6 | неверное имя и неверный пароль — одинаковый ответ | `DaoAuthenticationProvider` + `ApiExceptionHandler.handleAuthentication` | ✅ |
| 7 | `@SecurityScheme bearerAuth` (HTTP, JWT), применена к защищённым контроллерам | `config/OpenApiConfig`, `@SecurityRequirement` | ✅ |
| 8 | `@ParameterizedTest` + `@CsvSource` матрица по всей таблице, `jwt()` | `security/SecurityMatrixTest` (50 строк) | ✅ |
| 8 | вход верный/неверный, истёкший токен, чужой ключ, чужая выдача | `security/AuthIntegrationTest`, `JwtRolesConverterTest`, `AdminInitializerTest` | ✅ |
| доп. | refreshToken 7 дней, в БД хеш; `/refresh` (одноразовый); `/logout` | `V7__refresh_tokens.sql`, `entity/RefreshToken`, `AuthService.refresh/logout` | ✅ |

### 1.3. Технологии и точные версии

Версии взяты из собранного `target/library-1.0-SNAPSHOT.jar` (`BOOT-INF/lib`).

| Компонент | Версия |
|---|---|
| Java | 21 (`ms-21.0.12.1`) |
| Spring Boot | 4.1.2 |
| Spring Framework (`spring-core`) | 7.0.10 |
| Spring Security (`spring-security-core`, `-oauth2-jose`, `-oauth2-resource-server`) | 7.1.2 |
| Nimbus JOSE + JWT | 10.9.1 |
| Hibernate ORM | 7.4.13.Final |
| Flyway | 11.10.1 |
| PostgreSQL JDBC | 42.7.14 |
| PostgreSQL (Docker / Testcontainers) | 17 |
| springdoc-openapi | 3.1.1 |
| Tomcat embed | 11.0.27 |

### 1.4. Новые зависимости в `pom.xml`

| Зависимость | Scope | Зачем |
|---|---|---|
| `spring-boot-starter-security` | compile | фильтры Spring Security, `AuthenticationManager`, `PasswordEncoder`, `@EnableMethodSecurity`/`@PreAuthorize` |
| `spring-boot-starter-oauth2-resource-server` | compile | проверка JWT из заголовка `Authorization: Bearer` (`BearerTokenAuthenticationFilter`), `NimbusJwtEncoder`/`NimbusJwtDecoder` (тянет `nimbus-jose-jwt`) |
| `spring-boot-starter-security-test` | test | `SecurityMockMvcRequestPostProcessors.jwt()`, `@WithMockUser` |

Также в `pom.xml` добавлен `maven-surefire-plugin` с `<environmentVariables>`: тестовые
(ненастоящие) значения `JWT_SECRET`, `ADMIN_USERNAME`, `ADMIN_PASSWORD`. Без них контекст
Spring в тестах не поднимется: в `application.properties` у этих переменных нет значений
по умолчанию (специально — см. 14.1).

### 1.5. Изменения REST-контрактов (было → стало)

| Что | Было (ЛР 5) | Стало (ЛР 6) |
|---|---|---|
| Доступ к API | всё открыто | по таблице задания 4; без токена — 401, без прав — 403 |
| CRUD персон с ИНН (доп. фича ЛР 5) | `/api/users`, `/api/users/{id}` | **`/api/persons`, `/api/persons/{id}`**, только ADMIN (решение пользователя, глава 3) |
| `GET /api/loans/{id}` | всем | LIBRARIAN, ADMIN и читатель-владелец; чужая — 403 |
| Новые | — | `POST /api/auth/register`, `/login`, `/refresh`, `/logout`; `POST /api/admin/librarians`; `GET /api/me`, `GET /api/me/loans` |
| Ответы | — | 401/403 в `application/problem+json`; у 401 заголовок `WWW-Authenticate: Bearer` |

JSON-формат существующих эндпоинтов (книги, читатели, выдачи, отчёты) **не менялся**.

### 1.6. Карта изменений (все файлы)

`src/main/java/kg/course/library/` сокращено до `…/`.

| Файл | Статус | Что в нём и зачем |
|---|---|---|
| `pom.xml` | изменён | 3 зависимости безопасности; surefire с тестовыми env |
| `src/main/resources/application.properties` | изменён | `app.jwt.secret`, `app.jwt.access-ttl`, `app.jwt.refresh-ttl`, `app.admin.*` |
| `db/migration/V5__rename_users_to_persons.sql` | новый | `users` (ИНН) → `persons`, переименование ограничений и последовательности |
| `db/migration/V6__auth_users.sql` | новый | таблица учётных записей `users`, последовательность `reader_card_seq` |
| `db/migration/V7__refresh_tokens.sql` | новый | таблица `refresh_tokens` (доп. задание) |
| `…/entity/User.java` | **переписан** | раньше — персона с ИНН; теперь учётная запись (username, passwordHash, role, reader, enabled) |
| `…/entity/Person.java` | новый (переименован из `User`) | персона с ИНН, таблица `persons` |
| `…/entity/Role.java` | новый | enum `READER`, `LIBRARIAN`, `ADMIN` |
| `…/entity/RefreshToken.java` | новый | токен обновления: user, tokenHash, expiresAt |
| `…/repository/UserRepository.java` | **переписан** | `findByUsername` (с `@EntityGraph` на reader), `existsByUsername` |
| `…/repository/PersonRepository.java` | новый (переименован) | бывший `UserRepository` для персон |
| `…/repository/RefreshTokenRepository.java` | новый | `findByTokenHash`, `deleteAllByUserId` |
| `…/entity/Reader.java` | изменён | реализует `Persistable<String>`: `save` нового читателя — всегда INSERT, не `merge` (глава 5.3) |
| `…/repository/ReaderRepository.java` | изменён | `nextCardSequence()` — `nextval('reader_card_seq')` |
| `…/repository/LoanRepository.java` | изменён | `findByReaderCardNumberOrderByIssuedOnDescIdDesc`, `existsByIdAndReaderCardNumber` |
| `…/PersonService.java` | новый (переименован из `UserService`) | CRUD персон, `@PreAuthorize("hasRole('ADMIN')")` на изменениях |
| `…/LibraryService.java` | изменён | `@PreAuthorize(STAFF)` на 7 изменяющих методах; новый `loansOfReader` |
| `…/InvalidRefreshTokenException.java` | новый | `AuthenticationException` для недействительного refresh-токена (401) |
| `…/config/SecurityConfig.java` | новый | цепочка фильтров, правила доступа, BCrypt, AuthenticationManager, ключ, encoder/decoder, конвертер ролей, 401/403 |
| `…/config/OpenApiConfig.java` | новый | `@SecurityScheme bearerAuth` |
| `…/service/JwtService.java` | новый | выпуск access-токена (claims, HS256) |
| `…/service/AuthService.java` | новый | регистрация, библиотекарь, вход, refresh, logout, автономер билета, SHA-256 |
| `…/service/TokenPair.java` | новый | ответ входа/refresh |
| `…/service/DbUserDetailsService.java` | новый | `UserDetailsService` из таблицы `users` |
| `…/service/AdminInitializer.java` | новый | `ApplicationRunner`, создаёт администратора |
| `…/service/LoanSecurity.java` | новый | бин `loanSecurity`, метод `isOwner` |
| `…/web/AuthController.java` | новый | `/api/auth/register`, `/login`, `/refresh`, `/logout` |
| `…/web/AdminController.java` | новый | `/api/admin/librarians` |
| `…/web/MeController.java` | новый | `/api/me`, `/api/me/loans` |
| `…/web/MaxUtf8Bytes.java` | новый | ограничение длины строки в байтах UTF-8 (пароль ≤ 72 байт для BCrypt) |
| `…/web/RegisterRequest.java`, `LoginRequest.java`, `RefreshRequest.java`, `CreateLibrarianRequest.java`, `AccountResponse.java` | новые | DTO |
| `…/web/PersonsController.java`, `CreatePersonRequest.java`, `UpdatePersonRequest.java`, `PersonResponse.java` | новые (переименованы) | бывшие `UsersController`, `CreateUserRequest`, `UpdateUserRequest`, `UserResponse` |
| `…/web/ApiExceptionHandler.java` | изменён | обработчики `AuthenticationException` (401) и `AccessDeniedException` (403) |
| `…/web/LoanController.java` | изменён | `@PreAuthorize` на `findById`; `@SecurityRequirement` |
| `…/web/BookController.java` | изменён | `@SecurityRequirement` на `POST/PUT/DELETE` |
| `…/web/ReaderController.java`, `ReportController.java` | изменены | `@SecurityRequirement` на классе |
| удалены | — | `UserService.java`, `web/UsersController.java`, `web/CreateUserRequest.java`, `web/UpdateUserRequest.java`, `web/UserResponse.java` (переименованы в Person*) |
| `src/test/.../security/SecurityMatrixTest.java` | новый | матрица 50 строк |
| `src/test/.../security/AuthIntegrationTest.java` | новый | 22 сквозных теста с настоящими JWT |
| `src/test/.../security/JwtRolesConverterTest.java` | новый | конвертер `roles` → `ROLE_*` |
| `src/test/.../security/AdminInitializerTest.java` | новый | создание администратора, конфликт имени |
| `.gitignore` | новый | `target/`, `.env`, `.idea/workspace.xml`, lock-файлы (после критики, см. главу 17) |
| `src/test/.../LibraryApiIntegrationTest.java` | изменён | `@WithMockUser(roles = "ADMIN")` на классе |
| `src/test/.../web/BookControllerTest.java` | изменён | `@Import(SecurityConfig.class)`, `@WithMockUser(roles = "LIBRARIAN")`, мок `UserDetailsService` |
| `src/test/.../repository/RepositoryTest.java` | изменён | ожидание миграций V1–V7, проверка данных `persons` |
| `src/test/.../entity/EntitiesValidationTest.java` | изменён | тесты `Person` вместо старого `User` |
| `README.md` | изменён | раздел ЛР 6 |
| `docs/lab6/*` | новые | эта документация |

---

## Глава 2. Архитектура и ключевые решения

### 2.1. Слои и поток запроса

```
HTTP-запрос
  │
  ▼
Spring Security FilterChain (SecurityConfig.apiSecurityFilterChain)
  ├─ HeaderWriterFilter          — X-Content-Type-Options, X-Frame-Options, Cache-Control
  ├─ CsrfFilter                  — /api/** игнорируется
  ├─ BearerTokenAuthenticationFilter
  │     есть "Authorization: Bearer xxx" → JwtDecoder (подпись HS256 + exp/nbf)
  │       → JwtAuthenticationConverter (roles → ROLE_*) → SecurityContext
  │     неверный токен → AuthenticationEntryPoint → 401
  ├─ AnonymousAuthenticationFilter — нет токена → AnonymousAuthenticationToken
  ├─ ExceptionTranslationFilter  — превращает исключения доступа в 401/403
  └─ AuthorizationFilter         — правила requestMatchers(...) из задания 4
  │
  ▼
DispatcherServlet → @RestController (web)
  │   @PreAuthorize на LoanController.findById (владелец выдачи)
  ▼
Сервисы (LibraryService, PersonService, AuthService …)
  │   @PreAuthorize на изменяющих методах (прокси AuthorizationManagerBeforeMethodInterceptor)
  ▼
Spring Data JPA репозитории → PostgreSQL
```

Ошибки из фильтров (401/403) и из контроллеров/сервисов приходят в **один** обработчик —
`ApiExceptionHandler`, поэтому формат ProblemDetail одинаковый.

### 2.2. Почему так

| Решение | Причина | Альтернатива и почему отвергнута |
|---|---|---|
| Сессий нет (`STATELESS`), токен в заголовке | требование методички; REST-клиенту не нужен cookie | сессия + cookie — нужен CSRF, состояние на сервере |
| Симметричный ключ HMAC SHA-256 | требование методички; один сервис и выпускает, и проверяет | RSA-пара — нужна, когда проверяют другие сервисы; здесь лишняя сложность |
| Ключ — только из `JWT_SECRET`, без значения по умолчанию | секрет не должен лежать в репозитории; без него приложение не стартует | значение по умолчанию в properties — утечёт в git |
| `AuthenticationManager` = `ProviderManager(DaoAuthenticationProvider)` | требование методички; провайдер сам сравнивает BCrypt и скрывает «нет пользователя» | ручная проверка `passwordEncoder.matches` — легко сделать разные ответы для «нет имени» и «неверный пароль» |
| 401/403 через `HandlerExceptionResolver` → `ApiExceptionHandler` | единый ProblemDetail (`instance`, `title`) без копирования кода; ObjectMapper не нужен | писать JSON вручную в entry point — дублирование формата ЛР 3 |
| Проверка владельца — отдельный бин `loanSecurity` в `@PreAuthorize` | требование методички; логику можно тестировать отдельно | `if` в контроллере — смешивает авторизацию и бизнес-логику |
| `GET /api/loans/{id}` в URL-правилах — `authenticated()` | иначе читатель отсекался бы правилом `/api/loans/**` (LIBRARIAN, ADMIN) раньше `@PreAuthorize` | — |
| Refresh-токен — случайные 32 байта, в БД SHA-256 | утечка БД не даёт рабочих токенов; токен высокоэнтропийный, поэтому быстрый SHA-256 достаточен (BCrypt не нужен) | хранить сам токен — утечка БД = захват сессий |
| Время в JWT — `Instant.now()`, а не бин `Clock` | бин `Clock` в интеграционных тестах фиксирован на 2026-03-20; `JwtDecoder` проверяет `exp` по реальному времени — токен был бы сразу просрочен | — |
| Новые классы безопасности — в пакетах `service` и `config` | ЛР 10 требует пакеты `entity/repository/service/web/config` | пакет `security` — пришлось бы переносить в ЛР 10 |

### 2.3. Отклонения от методички (подтверждены пользователем)

1. **Таблица `users` уже была занята** доп. фичей ЛР 5 (персоны с ИНН, `/api/users`).
   Решение пользователя: старую таблицу переименовать в `persons`, эндпоинт — в
   `/api/persons`, доступ — только ADMIN. Подробно — глава 3.
2. **Номера миграций:** в методичке `V4__users.sql`; в проекте V4 уже занят
   (`V4__book_version.sql` из ЛР 5), V5 — переименование. Поэтому учётные записи —
   `V6__auth_users.sql`, refresh-токены — `V7__refresh_tokens.sql`.

### 2.4. Где лежат новые классы

```
kg.course.library
├── InvalidRefreshTokenException      (рядом с остальными исключениями проекта)
├── LibraryService, PersonService     (сервисы прошлых лаб остаются в корне пакета)
├── config/   SecurityConfig, OpenApiConfig, LibraryConfig
├── entity/   User, Role, RefreshToken, Person, …
├── repository/ UserRepository, RefreshTokenRepository, PersonRepository, …
├── service/  AuthService, JwtService, TokenPair, DbUserDetailsService, AdminInitializer, LoanSecurity
└── web/      AuthController, AdminController, MeController, DTO, ApiExceptionHandler, …
```

---

## Глава 3. Подготовка: конфликт таблицы users

### 3.1. Проблема

В ЛР 5 по заданию преподавателя была сделана доп. фича: таблица `users`
(`name`, `age`, `inn` — 14-значный ИНН, CHECK и UNIQUE), сущность `User`, CRUD `/api/users`.
Методичка ЛР 6 требует таблицу `users` и сущность `User` для учётных записей.
Две таблицы с одним именем невозможны.

### 3.2. Решение — миграция V5

`src/main/resources/db/migration/V5__rename_users_to_persons.sql`:

```sql
ALTER TABLE users RENAME TO persons;
ALTER TABLE persons RENAME CONSTRAINT users_pkey TO persons_pkey;
ALTER TABLE persons RENAME CONSTRAINT users_inn_key TO persons_inn_key;
ALTER TABLE persons RENAME CONSTRAINT users_inn_check TO persons_inn_check;
ALTER SEQUENCE users_id_seq RENAME TO persons_id_seq;
```

Построчно:

- `ALTER TABLE users RENAME TO persons` — переименование таблицы, **данные сохраняются**
  (две seed-записи из `V3__add.sql` остаются; это проверяет `RepositoryTest`).
- `RENAME CONSTRAINT users_pkey …` — PostgreSQL назвал первичный ключ по старому имени
  таблицы; за ним стоит **индекс** `users_pkey`. Имена индексов уникальны в схеме: если
  его не переименовать, `CREATE TABLE users (… PRIMARY KEY)` в V6 упадёт с
  `relation "users_pkey" already exists`.
- `users_inn_key` — то же для индекса уникальности ИНН.
- `users_inn_check` — CHECK-ограничение; конфликта бы не было, переименовано для порядка.
- `ALTER SEQUENCE users_id_seq …` — последовательность столбца `GENERATED ALWAYS AS IDENTITY`;
  новая таблица `users` создала бы свою `users_id_seq` → конфликт имён.

`V3__add.sql` не менялся: Flyway запрещает редактировать применённые миграции
(контрольная сумма в `flyway_schema_history`).

### 3.3. Код

Классы переименованы один в один, логика та же: `User` → `Person` (`@Table(name = "persons")`),
`UserRepository` → `PersonRepository`, `UserService` → `PersonService`,
`UsersController` → `PersonsController` (`@RequestMapping("/api/persons")`),
DTO `CreatePersonRequest`, `UpdatePersonRequest`, `PersonResponse`.
Изменяющие методы `PersonService` получили `@PreAuthorize("hasRole('ADMIN')")`,
URL-правило `/api/persons/**` — `hasRole(ADMIN)`.

### 3.4. Проверка

- `RepositoryTest.flywayMigrations_appliedSuccessfully` — применены V1–V7, в `persons` ≥ 2 строк.
- `EntitiesValidationTest.person_validInn_accepted`, `person_invalidInn_rejected`.
- `SecurityMatrixTest`: `LIBRARIAN GET /api/persons → 403`, `ADMIN GET /api/persons → 200`.
- Ручная проверка — `API_EXAMPLES.md`, раздел 10.

---

## Глава 4. Задание 1. Пользователи и роли

### 4.1. Требование

Зависимости Spring Security; таблица `users`; сущность `User`, enum `Role`,
`UserRepository.findByUsername`; бин `BCryptPasswordEncoder`, пароли только хешем;
администратор создаётся при старте из `ADMIN_USERNAME`/`ADMIN_PASSWORD`.

### 4.2. Миграция `V6__auth_users.sql`

```sql
CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('READER', 'LIBRARIAN', 'ADMIN')),
    card_number   VARCHAR(7)   UNIQUE REFERENCES readers (card_number),
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT users_card_only_for_reader CHECK ((role = 'READER') = (card_number IS NOT NULL))
);

CREATE SEQUENCE reader_card_seq START WITH 1;
```

- `id … IDENTITY` — суррогатный ключ, как в остальных таблицах проекта.
- `username … UNIQUE` — уникальное имя; индекс ускоряет `findByUsername`. Длина 50 совпадает
  с проверкой `@Pattern` в DTO (3–50 символов).
- `password_hash VARCHAR(100)` — BCrypt-хеш занимает 60 символов (`$2a$10$` + 53); запас на смену алгоритма.
- `role … CHECK` — в БД нельзя записать неизвестную роль.
- `card_number … UNIQUE REFERENCES readers` — внешний ключ на читателя; UNIQUE — один билет
  принадлежит одной учётке.
- `users_card_only_for_reader` — инвариант «билет заполняется **только** для READER и для
  READER обязателен»: `(role = 'READER')` и `(card_number IS NOT NULL)` должны совпадать.
- `enabled` — отключённый пользователь не может войти (`DisabledException` → 401).
- `reader_card_seq` — источник номеров билетов при регистрации (глава 5).

### 4.3. Сущность `User` и enum `Role`

`entity/Role.java`: `READER, LIBRARIAN, ADMIN`.

`entity/User.java` (ключевое):

```java
@Entity
@Table(name = "users")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_number")
    private Reader reader;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;
```

- `@GeneratedValue(IDENTITY)` — id выдаёт PostgreSQL (`GENERATED ALWAYS AS IDENTITY`).
- `@Enumerated(EnumType.STRING)` — в столбце строка `'READER'`, а не порядковый номер:
  перестановка констант enum не испортит данные.
- `@OneToOne(fetch = LAZY) @JoinColumn(name = "card_number")` — связь с читателем через FK;
  LAZY — читатель грузится только при обращении. Где он нужен сразу (выпуск JWT), репозиторий
  использует `@EntityGraph(attributePaths = "reader")`.
- Конструктор проверяет то же, что CHECK в БД (имя, хеш, роль, «билет только у READER»):
  ошибка видна сразу в Java, а не при `INSERT`.
- `toString()` **не** выводит `passwordHash` — хеш не попадёт в логи.
- `getCardNumber()` — номер билета или `null` (для JWT-утверждения `cardNumber`).

### 4.4. Репозиторий

```java
public interface UserRepository extends JpaRepository<User, Long> {
    @EntityGraph(attributePaths = "reader")
    Optional<User> findByUsername(String username);
    boolean existsByUsername(String username);
}
```

SQL для `findByUsername` (join читателя из-за `@EntityGraph`):

```sql
select u1_0.id, u1_0.enabled, u1_0.password_hash, r1_0.card_number, …, u1_0.role, u1_0.username
from users u1_0
left join readers r1_0 on r1_0.card_number = u1_0.card_number
where u1_0.username = ?
```

### 4.5. `PasswordEncoder`

```java
@Bean
public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
}
```

`BCryptPasswordEncoder()` — стоимость 10 (2¹⁰ раундов), соль 16 случайных байт генерируется
на каждый `encode` и хранится внутри строки хеша: `$2a$10$<22 символа соли><31 символ хеша>`.
Два одинаковых пароля дают разные хеши. `matches(raw, hash)` достаёт соль из хеша и сравнивает.

### 4.6. Администратор при старте — `service/AdminInitializer`

```java
@Component
public class AdminInitializer implements ApplicationRunner {
    public AdminInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder,
                            @Value("${app.admin.username}") String username,
                            @Value("${app.admin.password}") String password) {
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Переменные окружения ADMIN_USERNAME и ADMIN_PASSWORD не должны быть пустыми");
        }
        …
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var existing = userRepository.findByUsername(username);
        if (existing.isPresent()) {
            if (existing.get().getRole() != Role.ADMIN) {
                throw new IllegalStateException("ADMIN_USERNAME='" + username
                        + "' уже занято учётной записью с ролью " + existing.get().getRole() + …);
            }
            return;
        }
        userRepository.save(new User(username, passwordEncoder.encode(password), Role.ADMIN, null));
        log.info("Создан администратор '{}'", username);
    }
}
```

- `ApplicationRunner.run` вызывается после полного старта контекста (Flyway уже применил миграции).
- `@Value("${app.admin.username}")` → в properties `app.admin.username=${ADMIN_USERNAME}`.
  Нет переменной — старт падает с `Could not resolve placeholder 'ADMIN_USERNAME'`.
- Идемпотентно: при повторном старте администратор уже есть — ничего не делается.
- Если имя из `ADMIN_USERNAME` уже занято читателем или библиотекарем, старт **останавливается**
  с понятным сообщением: иначе приложение молча осталось бы без администратора
  (тест `AdminInitializerTest.failsStartup_whenNameTakenByNonAdmin`).
  Пароль существующего админа при смене `ADMIN_PASSWORD` **не** меняется (см. главу 17).
- В лог пишется только имя, пароль — никогда.

SQL при первом старте:

```sql
select … from users u1_0 left join readers r1_0 on … where u1_0.username=?
insert into users (card_number, enabled, password_hash, role, username) values (?, ?, ?, ?, ?) returning id
```

### 4.7. Проверка

- `AuthIntegrationTest.adminCreatedOnStartup_passwordStoredAsBcryptHash` — в БД есть ADMIN,
  `password_hash` начинается с `$2` и не равен паролю.
- Лог старта: `k.c.library.service.AdminInitializer : Создан администратор 'admin'`.

---

## Глава 5. Задание 2. Регистрация

### 5.1. Требование

`POST /api/auth/register` (username, password, fullName, category) — читатель с автономером
билета + пользователь READER **в одной транзакции**; пароль ≥ 8, буквы и цифры, иначе 400;
занятое имя — 409. `POST /api/admin/librarians` — только ADMIN.

### 5.2. DTO и валидация — `web/RegisterRequest`

```java
public record RegisterRequest(
        @NotBlank @Pattern(regexp = USERNAME_REGEX, message = USERNAME_MESSAGE) String username,
        @NotNull  @Pattern(regexp = PASSWORD_REGEX, message = PASSWORD_MESSAGE) String password,
        @NotBlank @Size(max = 255) String fullName,
        @NotNull ReaderCategory category
) {
    public static final String USERNAME_REGEX = "^[A-Za-z0-9._-]{3,50}$";
    public static final String PASSWORD_REGEX = "^(?=.*\\p{L})(?=.*\\d).{8,}$";
    public static final int PASSWORD_MAX_BYTES = 72;   // + @MaxUtf8Bytes(PASSWORD_MAX_BYTES) на поле password
}
```

- `PASSWORD_REGEX`:
  - `(?=.*\p{L})` — lookahead: где-то есть буква любого алфавита (`\p{L}` — Unicode-буква, кириллица тоже);
  - `(?=.*\d)` — есть цифра;
  - `.{8,}` — не менее 8 символов.
- `@MaxUtf8Bytes(72)` (`web/MaxUtf8Bytes.java`, свой `ConstraintValidator`) — не более **72 байт**
  UTF-8. Это предел BCrypt: Spring Security 7 на более длинном пароле бросает
  `IllegalArgumentException("password cannot be more than 72 bytes")`. Ограничение именно в
  байтах, а не в символах: кириллическая буква — 2 байта, поэтому пароль из 37 кириллических
  символов уже не помещается (тест `register_cyrillicPasswordOver72Bytes_returns400OnPasswordField`).
- `USERNAME_REGEX` — 3–50 символов латиница/цифры/`._-`: имя попадает в `sub` токена и в логи,
  без пробелов и спецсимволов.
- `category` — `ReaderCategory` (`STUDENT`, `TEACHER`, `GUEST`). Неизвестное значение → Jackson
  не разберёт тело → `HttpMessageNotReadableException` → 400 ProblemDetail (обработка ЛР 3).
- `@Valid` в контроллере → нарушение → `MethodArgumentNotValidException` → 400 со списком `errors`.

`CreateLibrarianRequest` (username, password) использует те же константы.

### 5.3. Сервис — `AuthService.registerReader`

```java
@Transactional
public User registerReader(String username, String password, String fullName, ReaderCategory category) {
    requireFreeUsername(username);
    Reader reader = readerRepository.save(new Reader(nextFreeCardNumber(), fullName, category));
    return userRepository.save(new User(username, passwordEncoder.encode(password), Role.READER, reader));
}

private String nextFreeCardNumber() {
    while (true) {
        long next = readerRepository.nextCardSequence();
        if (next > 99_999) throw new IllegalStateException("Закончились номера читательских билетов");
        String cardNumber = "R-%05d".formatted(next);
        if (!readerRepository.existsById(cardNumber)) return cardNumber;
    }
}
```

- `@Transactional` — обе вставки в одной транзакции. Если `INSERT INTO users` упадёт
  (например, параллельный запрос успел занять имя → нарушение UNIQUE), откатится и вставка
  читателя. Тест `register_takenUsername_returns409_andNoExtraReader` проверяет, что
  при 409 число читателей не меняется.
- `requireFreeUsername` — `existsByUsername` → `IllegalStateException` → 409 (обработчик ЛР 3).
  Гонку двух одновременных регистраций ловит UNIQUE в БД → `DataIntegrityViolationException` → тоже 409.
- Номер билета: `nextval('reader_card_seq')` (`ReaderRepository.nextCardSequence`, нативный запрос).
  Формат `R-%05d` совпадает с проверкой `Reader` (`R-\d{5}`). Номера, уже занятые вручную через
  `POST /api/readers` или seed (R-00001…R-00003), пропускаются — поэтому первый
  зарегистрированный получил `R-00004`. Последовательность не откатывается транзакцией —
  при откате номер «сгорает», это нормально.
- Пароль хешируется `passwordEncoder.encode` — в БД сырой пароль не попадает.
- `saveAndFlush` + `Reader implements Persistable<String>`: номер билета задаётся вручную, и без
  `Persistable` Spring Data вызвал бы `merge` (SELECT, затем UPDATE, если строка уже есть).
  При гонке с `POST /api/readers` того же номера `merge` молча перезаписал бы чужого читателя и
  привязал к нему новую учётку. Теперь новый `Reader` (`isNew() == true` до `@PostPersist`/`@PostLoad`)
  всегда вставляется INSERT'ом; дубликат → нарушение первичного ключа →
  `DataIntegrityViolationException` → 409 (тест `newReaderWithTakenCardNumber_isRejected_notMergedOverExisting`).

SQL одной регистрации:

```sql
select u1_0.id from users u1_0 where u1_0.username=? fetch first ? rows only   -- existsByUsername
select nextval('reader_card_seq')
select count(*) from readers r1_0 where r1_0.card_number=?                    -- existsById
insert into readers (category, full_name, card_number) values (?, ?, ?)            -- persist + flush
insert into users (card_number, enabled, password_hash, role, username) values (?, ?, ?, ?, ?) returning id
```

(Отдельного `select` перед вставкой читателя нет: благодаря `Persistable` вызывается `persist`, а не `merge`.)

### 5.4. Контроллер

```java
@PostMapping("/register")
public ResponseEntity<AccountResponse> register(@Valid @RequestBody RegisterRequest request) {
    User user = authService.registerReader(request.username(), request.password(),
            request.fullName(), request.category());
    return ResponseEntity.created(URI.create("/api/me")).body(AccountResponse.from(user));
}
```

`201 Created`, `Location: /api/me` (профиль доступен после входа), тело — `AccountResponse`
(id, username, role, cardNumber) **без хеша пароля**.

### 5.5. Создание библиотекаря

```java
@PreAuthorize("hasRole('ADMIN')")
@Transactional
public User createLibrarian(String username, String password) { … Role.LIBRARIAN, null … }
```

Двойная защита: URL `/api/admin/**` → `hasRole(ADMIN)` и `@PreAuthorize` на методе сервиса
(если метод когда-нибудь вызовут из другого места).

### 5.6. Примеры (полностью — `API_EXAMPLES.md`, разделы 3–4)

```http
POST /api/auth/register
{"username":"aibek","password":"Reader2026","fullName":"Айбек Токтоматов","category":"STUDENT"}

HTTP/1.1 201
Location: /api/me
Content-Type: application/json
{"id":2,"username":"aibek","role":"READER","cardNumber":"R-00004"}
```

```http
POST /api/auth/register   (пароль "password" — без цифр)
HTTP/1.1 400
Content-Type: application/problem+json
{"detail":"Переданные данные не прошли проверку","instance":"/api/auth/register","status":400,
 "title":"Bad Request","errors":[{"field":"password","message":"Пароль: не менее 8 символов, должен содержать буквы и цифры"}]}
```

```http
POST /api/auth/register   (имя aibek уже занято)
HTTP/1.1 409
Content-Type: application/problem+json
{"detail":"Имя пользователя aibek уже занято","instance":"/api/auth/register","status":409,"title":"Conflict"}
```

### 5.7. Тесты

`AuthIntegrationTest`: `register_createsReaderAndReaderUser`,
`register_weakPassword_returns400` (параметризованный: `short1`, `onlyletters`, `1234567890`, пустой),
`register_takenUsername_returns409_andNoExtraReader`,
`admin_createsLibrarian_whoCanLogInAndManageReaders`.
`SecurityMatrixTest`: `READER/LIBRARIAN POST /api/admin/librarians → 403`.

---

## Глава 6. Задание 3. Выпуск токенов

### 6.1. Требование

`POST /api/auth/login` → `accessToken`, `tokenType=Bearer`, `expiresIn` (сек); неверно — 401.
`AuthenticationManager` + `UserDetailsService` из БД. `NimbusJwtEncoder` HS256, ключ ≥ 32 байт
из `JWT_SECRET`. Claims: `sub`, `roles`, `cardNumber`, `iat`, `exp`. TTL 15 мин в properties.
`JwtDecoder` (`withSecretKey`), `JwtAuthenticationConverter` roles → `ROLE_*`.

### 6.2. `UserDetailsService` — `service/DbUserDetailsService`

```java
@Override
@Transactional(readOnly = true)
public UserDetails loadUserByUsername(String username) {
    return userRepository.findByUsername(username)
            .map(user -> org.springframework.security.core.userdetails.User
                    .withUsername(user.getUsername())
                    .password(user.getPasswordHash())
                    .roles(user.getRole().name())
                    .disabled(!user.isEnabled())
                    .build())
            .orElseThrow(() -> new UsernameNotFoundException("Пользователь не найден"));
}
```

- Возвращается стандартный `UserDetails` Spring Security (не наша сущность): имя, хеш,
  роль (`.roles("READER")` сам добавляет префикс `ROLE_`), `disabled`.
- `UsernameNotFoundException` клиенту не уходит: `DaoAuthenticationProvider` заменяет его на
  `BadCredentialsException` (`hideUserNotFoundExceptions = true` по умолчанию) и даже в этом
  случае выполняет «пустое» сравнение BCrypt, чтобы по времени ответа нельзя было понять,
  существует ли имя.

### 6.3. `AuthenticationManager`

```java
@Bean
public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
                                                   PasswordEncoder passwordEncoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
    provider.setPasswordEncoder(passwordEncoder);
    return new ProviderManager(provider);
}
```

`ProviderManager` перебирает провайдеры; единственный — `DaoAuthenticationProvider`:
грузит `UserDetails`, проверяет `enabled/locked/expired`, затем `passwordEncoder.matches`.
Объявление своего `AuthenticationManager` отключает автоконфигурацию Boot с генерируемым
паролем пользователя `user` (в логе нет «Using generated security password»).

### 6.4. Ключ, кодировщик, декодер

```java
@Bean
public SecretKey jwtSecretKey(@Value("${app.jwt.secret}") String secret) {
    byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
    if (bytes.length < 32) {
        throw new IllegalStateException(
                "Переменная окружения JWT_SECRET должна быть не короче 32 байт (сейчас " + bytes.length + ")");
    }
    return new SecretKeySpec(bytes, "HmacSHA256");
}

@Bean
public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
}

@Bean
public JwtDecoder jwtDecoder(SecretKey jwtSecretKey) {
    return NimbusJwtDecoder.withSecretKey(jwtSecretKey).macAlgorithm(MacAlgorithm.HS256).build();
}
```

- 32 байта = 256 бит — минимум для HS256 (RFC 7518: ключ не короче выхода хеша). Короче —
  приложение не стартует с понятным сообщением.
- `ImmutableSecret` — источник ключей Nimbus (`JWKSource`) с одним симметричным ключом.
- `NimbusJwtDecoder.withSecretKey(...).macAlgorithm(HS256)` — декодер принимает **только** HS256
  (токен с `alg: none` или другим алгоритмом отклоняется). Валидатор по умолчанию проверяет
  `exp` и `nbf` с допуском 60 секунд.

### 6.5. Выпуск токена — `service/JwtService`

```java
public String issueAccessToken(User user) {
    Instant now = Instant.now();
    JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
            .subject(user.getUsername())
            .claim("roles", List.of(user.getRole().name()))
            .issuedAt(now)
            .expiresAt(now.plus(accessTtl));
    if (user.getCardNumber() != null) {
        claims.claim("cardNumber", user.getCardNumber());
    }
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
}
```

- `accessTtl` — `@Value("${app.jwt.access-ttl}") Duration` (`15m` → 15 минут; Spring сам
  конвертирует строку `15m` в `Duration`).
- `roles` — список (на будущее у пользователя может быть несколько ролей).
- `cardNumber` — только у читателя.
- Почему `Instant.now()`, а не бин `Clock` — см. 2.2.

Структура выпущенного токена (три части base64url через точку):

```
header : {"alg":"HS256"}
payload: {"sub":"aibek","roles":["READER"],"cardNumber":"R-00004","iat":<сек>,"exp":<iat + 900>}
signature: HMAC-SHA256(base64url(header) + "." + base64url(payload), JWT_SECRET)
```

`exp − iat = 900` секунд (проверяет `login_validCredentials_returnsTokenWithClaims`).

### 6.6. Вход — `AuthService.login`

```java
@Transactional
public TokenPair login(String username, String password) {
    authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username, password));
    User user = userRepository.findByUsername(username)
            .orElseThrow(() -> new BadCredentialsException("Неверное имя пользователя или пароль"));
    return issueTokens(user);
}
```

Пароль длиннее 72 байт отклоняется до `authenticate` тем же `BadCredentialsException`: иначе
BCrypt бросил бы `IllegalArgumentException` и клиент получил бы 400 вместо 401
(тест `login_passwordOver72Bytes_returns401NotBadRequest`).

`authenticate` бросает `BadCredentialsException` (неверное имя или пароль) или
`DisabledException` (учётка отключена). Оба — `AuthenticationException`, которое
`ApiExceptionHandler` превращает в одинаковый 401 (глава 9).

Ответ `TokenPair`:

```json
{"accessToken":"eyJ…","tokenType":"Bearer","expiresIn":900,
 "refreshToken":"<43 символа base64url>","refreshExpiresIn":604800}
```

### 6.7. Конвертер ролей

```java
@Bean
public JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
    authorities.setAuthoritiesClaimName("roles");
    authorities.setAuthorityPrefix("ROLE_");
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(authorities);
    return converter;
}
```

По умолчанию Spring берёт полномочия из `scope`/`scp` с префиксом `SCOPE_`.
Spring Security 7 дополнительно добавляет полномочие фактора входа `FACTOR_BEARER`
(основа многофакторной аутентификации); на правила `hasRole` оно не влияет
(тест `JwtRolesConverterTest`). Здесь —
из `roles` с префиксом `ROLE_`: `["READER"]` → `ROLE_READER`, и тогда работают
`hasRole('READER')` и `hasAnyRole('LIBRARIAN','ADMIN')`. Имя принципала (`authentication.getName()`)
— утверждение `sub`.

### 6.8. Тесты

`AuthIntegrationTest`: `login_validCredentials_returnsTokenWithClaims` (декодирует токен
бином `JwtDecoder`, проверяет sub/roles/cardNumber/TTL), `login_wrongPasswordAndUnknownUser_giveIdenticalResponse401`,
`validToken_opensMeEndpoints`.

---

## Глава 7. Задание 4. Правила доступа

### 7.1. Цепочка фильтров

```java
http
    .csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"))
    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
    .authorizeHttpRequests(auth -> auth
        .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
        .requestMatchers("/api/auth/**").permitAll()
        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
        .requestMatchers("/error").permitAll()
        .requestMatchers(HttpMethod.GET, "/api/books/**").permitAll()
        .requestMatchers("/api/books/**").hasAnyRole(LIBRARIAN, ADMIN)
        .requestMatchers(HttpMethod.GET, "/api/loans/{id}").authenticated()
        .requestMatchers("/api/readers/**", "/api/loans/**").hasAnyRole(LIBRARIAN, ADMIN)
        .requestMatchers("/api/reports/**").hasAnyRole(LIBRARIAN, ADMIN)
        .requestMatchers("/api/admin/**").hasRole(ADMIN)
        .requestMatchers("/api/persons/**").hasRole(ADMIN)
        .requestMatchers("/api/me/**").hasRole("READER")
        .anyRequest().authenticated())
    .oauth2ResourceServer(oauth -> oauth
        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
        .authenticationEntryPoint(problemAuthenticationEntryPoint)
        .accessDeniedHandler(problemAccessDeniedHandler))
    .exceptionHandling(ex -> ex
        .authenticationEntryPoint(problemAuthenticationEntryPoint)
        .accessDeniedHandler(problemAccessDeniedHandler));
```

Построчно:

- `csrf.ignoringRequestMatchers("/api/**")` — CSRF-защита не проверяет токен для API: браузер
  не подставляет заголовок `Authorization` сам, поэтому подделать запрос с чужим JWT нельзя
  (ответ на контрольный вопрос 6). Для будущих веб-страниц ЛР 8 CSRF останется включённым.
- `STATELESS` — Spring Security не создаёт `HttpSession` и не хранит `SecurityContext` между
  запросами: каждый запрос аутентифицируется по своему токену.
- Правила проверяются **сверху вниз до первого совпадения**, поэтому частные стоят выше общих:
  - `POST /api/auth/logout` выше `/api/auth/**`: выход требует токен — по нему понятно,
    чьи refresh-токены отзывать;
  - `GET /api/books/**` (всем) выше `/api/books/**` (персонал);
  - `GET /api/loans/{id}` (любой вошедший) выше `/api/loans/**` — дальше решает `@PreAuthorize`
    (глава 8). `{id}` — шаблон из одного сегмента пути, `/api/loans/1/return` под него не попадает.
- `/error` открыт: при необработанной ошибке Tomcat делает внутренний forward на `/error`;
  если его закрыть, вместо исходной ошибки клиент получит 401.
- `hasRole("X")` проверяет полномочие `ROLE_X`, `hasAnyRole` — любое из списка.
- `anyRequest().authenticated()` — всё остальное только с токеном
  (`GET /api/unknown` без токена → 401, с токеном → 404).
- `oauth2ResourceServer().jwt()` — включает `BearerTokenAuthenticationFilter` и `JwtDecoder`.
- Entry point и access-denied handler задаются и для resource server (ошибки самого токена),
  и для `exceptionHandling` (нет токена вовсе / нет прав) — во всех случаях единый ProblemDetail.

### 7.2. Таблица доступа (итог)

| Запрос | Доступ | Проверено строками матрицы |
|---|---|---|
| `/api/auth/**`, Swagger UI, `/v3/api-docs/**` | все | `ANONYMOUS POST /api/auth/login → 400`, `GET /v3/api-docs → 200`, `GET /swagger-ui/index.html → 200` |
| `POST /api/auth/logout` | аутентифицированные | `ANONYMOUS → 401`, `READER → 204` |
| `GET /api/books/**` | все | `ANONYMOUS GET /api/books → 200` и др. |
| `POST/PUT/DELETE /api/books/**` | LIBRARIAN, ADMIN | 401 / 403 / 400 / 404 |
| `/api/readers/**`, `/api/loans/**` | LIBRARIAN, ADMIN | 401 / 403 / 200 / 400 / 404 |
| `GET /api/loans/{id}` | LIBRARIAN, ADMIN, владелец | `READER → 403` (чужая), `LIBRARIAN → 404` |
| `/api/reports/**` | LIBRARIAN, ADMIN | 401 / 403 / 200 |
| `/api/admin/**` | ADMIN | 401 / 403 / 403 / 400 |
| `/api/persons/**` | ADMIN | 403 / 200 |
| `/api/me/**` | READER | 401 / 403 / 403 / 200 |
| остальные | аутентифицированные | `ANONYMOUS → 401`, `READER → 404` |

### 7.3. `GET /api/me`, `GET /api/me/loans` — `web/MeController`

```java
@GetMapping
public ReaderResponse me(@AuthenticationPrincipal Jwt jwt) {
    return ReaderResponse.from(library.getReader(cardNumber(jwt)));
}

@GetMapping("/loans")
public List<LoanResponse> myLoans(@AuthenticationPrincipal Jwt jwt) {
    LocalDate today = LocalDate.now(clock);
    return library.loansOfReader(cardNumber(jwt)).stream()
            .map(loan -> LoanResponse.from(loan, today))
            .toList();
}
```

- `@AuthenticationPrincipal Jwt jwt` — Spring подставляет проверенный токен из `SecurityContext`.
- Номер билета — `jwt.getClaimAsString("cardNumber")`; **параметра запроса нет**, поэтому
  получить чужие данные невозможно (подписанный токен изменить нельзя).
- `/api/me/loans` — **все** выдачи читателя (активные и возвращённые), новые сверху:
  `LoanRepository.findByReaderCardNumberOrderByIssuedOnDescIdDesc` с `@EntityGraph(book, reader)`
  (без N+1). Поле `overdue` считается по бину `Clock`, как в остальных ответах.

SQL `/api/me/loans`:

```sql
select l1_0.id, b1_0.isbn, …, r1_0.card_number, …
from loans l1_0
join readers r1_0 on r1_0.card_number = l1_0.card_number
join books b1_0 on b1_0.isbn = l1_0.book_isbn
where r1_0.card_number = ?
order by l1_0.issued_on desc, l1_0.id desc
```

### 7.4. Что видит клиент

Полные ответы — `API_EXAMPLES.md`, разделы 5 и 11:

- `GET /api/me` с токеном читателя → `200 {"cardNumber":"R-00004","fullName":"Айбек Токтоматов","category":"STUDENT"}`;
- без токена → `401` + `WWW-Authenticate: Bearer`;
- токеном библиотекаря → `403`.

---

## Глава 8. Задание 5. Защита на уровне методов

### 8.1. `@EnableMethodSecurity`

Стоит на `SecurityConfig`. Включает обработку `@PreAuthorize`/`@PostAuthorize`: Spring
оборачивает бины с такими аннотациями в прокси, и перед вызовом метода
`AuthorizationManagerBeforeMethodInterceptor` вычисляет SpEL-выражение по текущему
`Authentication`. Отказ → `AuthorizationDeniedException` (подкласс `AccessDeniedException`).

### 8.2. `@PreAuthorize` в `LibraryService`

```java
private static final String STAFF = "hasAnyRole('LIBRARIAN', 'ADMIN')";

@PreAuthorize(STAFF) @Transactional public Book updateBook(…)
@PreAuthorize(STAFF) @Transactional public Book addBook(…)
@PreAuthorize(STAFF) @Transactional public void removeBook(…)
@PreAuthorize(STAFF) @Transactional public Reader registerReader(…)
@PreAuthorize(STAFF) @Transactional public Loan issueBook(…)
@PreAuthorize(STAFF) @Transactional public List<Loan> issueBooksBatch(…)
@PreAuthorize(STAFF) @Transactional public Loan returnBook(…)
```

Роли — по таблице задания 4: книги, читателей и выдачи меняет только персонал. Методы чтения
не аннотированы: они вызываются и из открытых эндпоинтов (`GET /api/books`), и из `/api/me`.

Интерцептор `@PreAuthorize` в Spring Security имеет более высокий приоритет, чем
транзакционный (`@Transactional` по умолчанию — `LOWEST_PRECEDENCE`), поэтому проверка прав
выполняется до открытия транзакции — отказ не трогает БД.

Регистрация читателя (`/api/auth/register`) идёт через `AuthService`, который пишет в
`ReaderRepository` напрямую: аноним не может вызвать `LibraryService.registerReader`.

### 8.3. Владелец выдачи — `@loanSecurity.isOwner`

`web/LoanController`:

```java
@GetMapping("/{id}")
@PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN') or @loanSecurity.isOwner(#id, authentication)")
public LoanResponse findById(@PathVariable long id) { … }
```

- `@loanSecurity` — ссылка SpEL на бин с именем `loanSecurity`.
- `#id` — параметр метода (имена параметров доступны, т. к. Spring Boot parent компилирует
  с флагом `-parameters`).
- `authentication` — текущий `Authentication`.
- Персонал проходит по первой части выражения, и до `isOwner` дело не доходит.

`service/LoanSecurity`:

```java
@Component("loanSecurity")
public class LoanSecurity {
    @Transactional(readOnly = true)
    public boolean isOwner(long loanId, Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }
        String cardNumber = jwt.getClaimAsString("cardNumber");
        return cardNumber != null && loanRepository.existsByIdAndReaderCardNumber(loanId, cardNumber);
    }
}
```

- Один запрос `select l1_0.id from loans l1_0 where l1_0.id=? and l1_0.card_number=? fetch first ? rows only` —
  выдача не загружается целиком.
- Несуществующая выдача для читателя → `false` → **403**, а не 404: читатель не узнаёт,
  какие номера выдач существуют.

**Почему проверка владельца — на уровне методов, а не URL:** URL-правило видит только путь и
роль; чтобы знать владельца, нужно прочитать выдачу из БД по `id`. Это делает выражение
`@PreAuthorize` с доступом к параметрам метода (контрольный вопрос 8).

### 8.4. Пример

```http
GET /api/loans/1   (читатель R-00004, выдача его)  → 200 {"id":1,"isbn":"9785446109149","cardNumber":"R-00004",…}
GET /api/loans/2   (выдача читателя R-00001)        → 403 {"detail":"Недостаточно прав для выполнения операции",…}
```

### 8.5. Тесты

`AuthIntegrationTest.reader_seesOwnLoan_butGets403ForForeignLoan` — настоящие токены двух
читателей, выдача через API от администратора; владелец → 200, чужой → 403 (problem+json),
`/api/me/loans` владельца содержит эту выдачу.
`SecurityMatrixTest`: `READER GET /api/loans/999999 → 403`, `LIBRARIAN … → 404`.

---

## Глава 9. Задание 6. Ответы при отказе в доступе

### 9.1. Entry point и access denied handler

```java
@Bean
public AuthenticationEntryPoint problemAuthenticationEntryPoint(
        @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
    return (request, response, ex) -> {
        if (resolver.resolveException(request, response, null, ex) == null && !response.isCommitted()) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
        }
    };
}

@Bean
public AccessDeniedHandler problemAccessDeniedHandler(
        @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
    return (request, response, ex) -> {
        if (resolver.resolveException(request, response, null, ex) == null && !response.isCommitted()) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
        }
    };
}
```

- Ошибки фильтров возникают **до** `DispatcherServlet`, и `@RestControllerAdvice` сам их не видит.
  `handlerExceptionResolver` — составной резолвер Spring MVC; вызов `resolveException` с
  `handler = null` отдаёт исключение глобальным `@ExceptionHandler` из `ApiExceptionHandler`.
  Так 401/403 из фильтров и из контроллеров формируются одним кодом.
- Запасной путь: если резолвер вернул `null` (никто не обработал исключение), ответ
  всё равно получит код 401/403 через `sendError`, а не пустой 200.
- `@Qualifier` нужен: в контексте два бина типа `HandlerExceptionResolver`
  (`handlerExceptionResolver` и `errorAttributes`).

### 9.2. Обработчики в `ApiExceptionHandler`

```java
@ExceptionHandler(AuthenticationException.class)
public ResponseEntity<Object> handleAuthentication(AuthenticationException ex, WebRequest request) {
    String detail;
    if (ex instanceof BadCredentialsException || ex instanceof AccountStatusException) {
        detail = "Неверное имя пользователя или пароль";
    } else if (ex instanceof InvalidRefreshTokenException) {
        detail = ex.getMessage();
    } else {
        detail = "Требуется аутентификация: токен отсутствует, недействителен или истёк";
    }
    HttpHeaders headers = new HttpHeaders();
    headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    return handleExceptionInternal(ex, problemDetail(HttpStatus.UNAUTHORIZED, detail, request),
            headers, HttpStatus.UNAUTHORIZED, request);
}

@ExceptionHandler(AccessDeniedException.class)
public ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex, WebRequest request) {
    return toResponse(ex, HttpStatus.FORBIDDEN, "Недостаточно прав для выполнения операции", request);
}
```

- `BadCredentialsException` (неверное имя **или** пароль) и `AccountStatusException`
  (`DisabledException`, `LockedException` …) → **один и тот же текст**. Иначе по разным
  сообщениям можно перебором узнать существующие имена.
- `InvalidBearerTokenException` (истёк, чужая подпись, мусор) и
  `InsufficientAuthenticationException` (нет токена) → «требуется аутентификация». Причину
  (истёк или подделан) клиенту не сообщаем.
- `WWW-Authenticate: Bearer` — по RFC 6750 сервер с 401 указывает схему аутентификации.
- 403 — для `AccessDeniedException` из `AuthorizationFilter` (URL) и из `@PreAuthorize`
  (`AuthorizationDeniedException`). Без этого обработчика `@PreAuthorize` в контроллере дал бы
  500: исключение поймал бы общий `@ExceptionHandler(Exception.class)` из ЛР 3.
- Контент — `application/problem+json`, поля `type`, `title`, `status`, `detail`, `instance`.

### 9.3. Полные ответы

```http
HTTP/1.1 401
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Неверное имя пользователя или пароль","instance":"/api/auth/login","status":401,"title":"Unauthorized"}
```

```http
HTTP/1.1 401
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{"detail":"Требуется аутентификация: токен отсутствует, недействителен или истёк","instance":"/api/me","status":401,"title":"Unauthorized"}
```

```http
HTTP/1.1 403
Content-Type: application/problem+json

{"detail":"Недостаточно прав для выполнения операции","instance":"/api/loans/2","status":403,"title":"Forbidden"}
```

### 9.4. Тесты

`AuthIntegrationTest`: `noToken_returns401ProblemJson` (заголовок `WWW-Authenticate`, тип,
`status`, `instance`), `expiredToken_returns401`, `tokenSignedWithForeignKey_returns401`,
`malformedToken_returns401`, `login_wrongPasswordAndUnknownUser_giveIdenticalResponse401`
(тела ответов совпадают **побайтно**).

---

## Глава 10. Задание 7. Документация API

### 10.1. Схема безопасности — `config/OpenApiConfig`

```java
@Configuration
@SecurityScheme(
        name = OpenApiConfig.BEARER_AUTH,
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Access-токен из POST /api/auth/login (без префикса Bearer)")
public class OpenApiConfig {
    public static final String BEARER_AUTH = "bearerAuth";
}
```

- `type = HTTP`, `scheme = "bearer"` — схема HTTP Authorization по RFC 6750.
- `bearerFormat = "JWT"` — подсказка для Swagger UI.

### 10.2. Применение

`@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)`:

- на классах: `LoanController`, `ReaderController`, `ReportController`, `PersonsController`,
  `AdminController`, `MeController`;
- на методах: `BookController.create/update/delete` (GET книг открыт — без замка),
  `AuthController.logout`.

### 10.3. Проверка

`GET /v3/api-docs` (снято с работающего приложения):

```json
"components":{"securitySchemes":{"bearerAuth":{"type":"http","description":"Access-токен из POST /api/auth/login (без префикса Bearer)","scheme":"bearer","bearerFormat":"JWT"}}}
"/api/loans/{id}": {"get": {"security":[{"bearerAuth":[]}], …}}
"/api/books": {"get": {…без security…}, "post": {"security":[{"bearerAuth":[]}], …}}
```

`GET /swagger-ui/index.html` → 200.

Руками: открыть <http://localhost:8080/swagger-ui.html> → **Authorize** → вставить `accessToken`
из `POST /api/auth/login` → у защищённых операций появляется закрытый замок, «Try it out»
отправляет `Authorization: Bearer …` и получает 200. Без авторизации те же операции дают 401.
Скриншот в репозиторий не прикладывался — проверьте руками перед защитой.

---

## Глава 11. Задание 8. Тестирование безопасности

### 11.1. Матрица — `security/SecurityMatrixTest`

```java
@ParameterizedTest(name = "{0} {1} {2} -> {3}")
@CsvSource({
        "ANONYMOUS, POST,   /api/auth/login,                     400",
        "READER,    POST,   /api/books,                          403",
        "LIBRARIAN, POST,   /api/books,                          400",
        …  // всего 50 строк
})
void accessMatrix(String role, String method, String url, int expectedStatus) throws Exception {
    MockHttpServletRequestBuilder request = request(HttpMethod.valueOf(method), url);
    if (!method.equals("GET") && !method.equals("DELETE")) {
        request.contentType(MediaType.APPLICATION_JSON).content("{}");
    }
    if (!role.equals("ANONYMOUS")) {
        request.with(jwt()
                .jwt(token -> {
                    token.subject("matrix-" + role.toLowerCase()).claim("roles", List.of(role));
                    if (role.equals("READER")) token.claim("cardNumber", "R-00001");
                })
                .authorities(new SimpleGrantedAuthority("ROLE_" + role)));
    }
    mockMvc.perform(request).andExpect(status().is(expectedStatus));
}
```

- `jwt()` из `spring-security-test` кладёт в `SecurityContext` готовый `JwtAuthenticationToken`
  (подпись не проверяется — проверяются **правила**). `.authorities(ROLE_X)` задаёт полномочия
  явно (по умолчанию `jwt()` даёт `SCOPE_read`).
- Контекст — полный `@SpringBootTest` на PostgreSQL 17 в Testcontainers, данные — seed V2.
- **Как читать ожидаемые коды:** запросы подобраны так, чтобы ничего не менять в БД.
  Разрешённый доступ виден по коду бизнес-логики — `200`, `400` (пустое тело `{}` не прошло
  валидацию), `404` (несуществующий объект), `204` (logout). Запрещённый — `401`/`403`.
  Так одна матрица проверяет и пропуск, и отказ без побочных эффектов.
- Покрыты все строки таблицы задания 4 плюс `/api/persons/**`, `POST /api/auth/logout` и
  `GET /api/loans/{id}`. Каждая строка — отдельный тест в отчёте: `READER POST /api/books -> 403`.

### 11.2. Сквозные тесты — `security/AuthIntegrationTest`

Настоящие токены: вход через `/api/auth/login`, проверка фильтром resource server.

| Тест | Что проверяет |
|---|---|
| `adminCreatedOnStartup_passwordStoredAsBcryptHash` | админ создан; хеш BCrypt, не пароль |
| `register_createsReaderAndReaderUser` | 201, роль READER, билет `R-…`, читатель в БД, хеш в БД |
| `register_cyrillicPasswordOver72Bytes_returns400OnPasswordField` | 37 кириллических символов (73 байта) → 400 по полю password; 36 символов → 201 |
| `login_passwordOver72Bytes_returns401NotBadRequest` | пароль 80 байт при входе → 401, не 400 |
| `newReaderWithTakenCardNumber_isRejected_notMergedOverExisting` | `saveAndFlush` нового `Reader` с занятым номером → ошибка, чужой читатель не перезаписан |
| `register_weakPassword_returns400` ×4 | `short1`, `onlyletters`, `1234567890`, пустой → 400, `errors[].field = password` |
| `register_takenUsername_returns409_andNoExtraReader` | 409, лишний читатель не создан (транзакция) |
| `admin_createsLibrarian_whoCanLogInAndManageReaders` | админ создаёт LIBRARIAN; тот входит и читает `/api/readers` |
| `login_validCredentials_returnsTokenWithClaims` | Bearer, 900, 604800; claims sub/roles/cardNumber; exp−iat = 15 мин |
| `login_wrongPasswordAndUnknownUser_giveIdenticalResponse401` | тела 401 идентичны |
| `validToken_opensMeEndpoints` | `/api/me` по токену возвращает своего читателя |
| `noToken_returns401ProblemJson` | 401, `WWW-Authenticate: Bearer`, problem+json, `instance` |
| `expiredToken_returns401` | токен подписан правильным ключом, но `exp` 1 ч 45 мин назад |
| `tokenSignedWithForeignKey_returns401` | токен подписан другим 32+-байтным ключом |
| `malformedToken_returns401` | `Bearer not.a.jwt` |
| `reader_seesOwnLoan_butGets403ForForeignLoan` | своя выдача 200, чужая 403, `/api/me/loans` |
| `refresh_issuesNewPair_andOldRefreshTokenBecomesInvalid` | ротация; повтор старого → 401; в БД нет сырого токена |
| `logout_revokesAllRefreshTokens` | после logout обе сессии не обновляются |
| `refresh_unknownToken_returns401` | текст «Токен обновления недействителен или истёк» |

Истёкший токен и токен с чужим ключом создаются в тесте вручную: первый — бином `JwtEncoder`
приложения с `iat`/`exp` в прошлом (дальше допуска 60 с), второй — отдельным
`NimbusJwtEncoder` с другим ключом.

Дополнительно (модульные, без контекста Spring):

- `JwtRolesConverterTest` — `roles: ["READER","LIBRARIAN"]` → `ROLE_READER`, `ROLE_LIBRARIAN`
  (+ `FACTOR_BEARER` от Spring Security 7), имя = `sub`. Матрица задаёт полномочия явно, поэтому
  конвертер проверяется отдельно;
- `AdminInitializerTest` (4) — создаёт, если нет; не трогает существующего ADMIN; падает,
  если имя занято не-админом; пустые учётные данные.

### 11.3. Что изменилось в старых тестах

- `LibraryApiIntegrationTest` — `@WithMockUser(roles = "ADMIN")` на классе: сценарии ЛР 3–5
  выполняются от администратора (без этого все 24 теста получили бы 401).
- `BookControllerTest` (`@WebMvcTest`) — `@Import(SecurityConfig.class)`: в срезе действуют
  боевые правила, а не автоконфигурация Boot по умолчанию; `@WithMockUser(roles = "LIBRARIAN")`;
  `@MockitoBean UserDetailsService` — нужен бину `AuthenticationManager`.
- `RepositoryTest` — ожидание миграций V1–V7.

---

## Глава 12. Дополнительное задание. Токены обновления

### 12.1. Требование

При входе дополнительно выдаётся `refreshToken` — случайная строка на 7 дней; в БД только хеш.
`POST /api/auth/refresh` — новая пара, использованный токен недействителен.
`POST /api/auth/logout` — отзыв всех refresh-токенов пользователя.

### 12.2. Хранение — `V7__refresh_tokens.sql`, `entity/RefreshToken`

```sql
CREATE TABLE refresh_tokens (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
```

- `token_hash VARCHAR(64)` — SHA-256 в hex = 64 символа; UNIQUE + индекс для поиска при refresh.
  (Сначала был `CHAR(64)`, но Hibernate при `ddl-auto=validate` не сопоставляет `bpchar` со
  `String` — тип заменён до первого применения миграции.)
- `ON DELETE CASCADE` — удаление пользователя удаляет его токены.
- `idx_refresh_tokens_user_id` — для `DELETE … WHERE user_id = ?` при logout.
- `TIMESTAMPTZ` ↔ `Instant` в Java.

### 12.3. Выпуск

```java
private TokenPair issueTokens(User user) {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);                                   // SecureRandom
    String rawRefresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    refreshTokenRepository.save(new RefreshToken(user, sha256(rawRefresh), Instant.now().plus(refreshTtl)));
    return new TokenPair(jwtService.issueAccessToken(user), "Bearer", jwtService.accessTtlSeconds(),
            rawRefresh, refreshTtl.toSeconds());
}
```

- 32 байта `SecureRandom` = 256 бит энтропии → 43 символа base64url (без `=`, безопасно в JSON и URL).
- В БД — `sha256(rawRefresh)` в hex. Почему SHA-256, а не BCrypt: у токена 256 бит случайности,
  перебор невозможен, соль и «медленность» не нужны; зато SHA-256 детерминирован —
  можно искать по хешу индексом.
- `refreshTtl` — `app.jwt.refresh-ttl=7d`.

### 12.4. Обновление — ротация

```java
@Transactional(noRollbackFor = InvalidRefreshTokenException.class)
public TokenPair refresh(String rawRefreshToken) {
    RefreshToken stored = refreshTokenRepository.findByTokenHash(sha256(rawRefreshToken))
            .orElseThrow(InvalidRefreshTokenException::new);
    refreshTokenRepository.delete(stored);
    if (stored.isExpired(Instant.now()) || !stored.getUser().isEnabled()) {
        throw new InvalidRefreshTokenException();
    }
    return issueTokens(stored.getUser());
}
```

- Использованный токен **удаляется** до выпуска нового → повторное использование даёт 401.
- Просроченный тоже удаляется; `noRollbackFor` нужен, чтобы удаление сохранилось, хотя метод
  завершается исключением (по умолчанию `RuntimeException` откатывает транзакцию).
- Отключённый пользователь не может обновиться.
- `findByTokenHash` с `@EntityGraph({"user", "user.reader"})` — пользователь и билет
  приходят одним запросом (нужны для claims нового access-токена).

SQL refresh:

```sql
select r1_0.id, r1_0.expires_at, r1_0.token_hash, u1_0.id, …, r2_0.card_number, …
from refresh_tokens r1_0
join users u1_0 on u1_0.id = r1_0.user_id
left join readers r2_0 on r2_0.card_number = u1_0.card_number
where r1_0.token_hash = ?
delete from refresh_tokens where id = ?
insert into refresh_tokens (expires_at, token_hash, user_id) values (?, ?, ?) returning id
```

### 12.5. Выход

```java
@Transactional
public int logout(String username) {
    return userRepository.findByUsername(username)
            .map(user -> refreshTokenRepository.deleteAllByUserId(user.getId()))
            .orElse(0);
}
```

`deleteAllByUserId` — `@Modifying @Query("delete from RefreshToken t where t.user.id = :userId")`,
один SQL `delete from refresh_tokens where user_id = ?` — отзывает **все** сессии пользователя.
`POST /api/auth/logout` требует access-токен (имя берётся из `sub`), ответ `204 No Content`.

Ограничение: уже выданный access-токен после logout действует до своего `exp` (≤ 15 мин) —
JWT проверяется без обращения к БД (см. ответ на контрольный вопрос 9).

### 12.6. Примеры

```http
POST /api/auth/refresh  {"refreshToken":"<из входа>"}
HTTP/1.1 200
{"accessToken":"eyJ…","tokenType":"Bearer","expiresIn":900,"refreshToken":"<новый>","refreshExpiresIn":604800}

POST /api/auth/refresh  {"refreshToken":"<тот же старый>"}
HTTP/1.1 401
WWW-Authenticate: Bearer
{"detail":"Токен обновления недействителен или истёк","instance":"/api/auth/refresh","status":401,"title":"Unauthorized"}

POST /api/auth/logout   Authorization: Bearer <access>
HTTP/1.1 204
```

---

## Глава 13. Миграции БД и схема после ЛР 6

### 13.1. Применённые миграции

| № | Файл | Лаба | Содержание |
|---|---|---|---|
| V1 | `V1__init.sql` | 4 | `authors`, `books`, `book_authors`, `readers`, `loans` |
| V2 | `V2__seed.sql` | 4 | 4 книги, 5 авторов, 3 читателя R-00001…R-00003 |
| V3 | `V3__add.sql` | 5 (доп.) | таблица `users` с ИНН + 2 записи |
| V4 | `V4__book_version.sql` | 5 | `books.version` (`@Version`) |
| V5 | `V5__rename_users_to_persons.sql` | **6** | `users` → `persons` |
| V6 | `V6__auth_users.sql` | **6** | учётные записи `users`, `reader_card_seq` |
| V7 | `V7__refresh_tokens.sql` | **6** | `refresh_tokens` |

**Следующий свободный номер — V8.**

### 13.2. Схема (таблицы и связи)

```
authors (id PK, name UNIQUE)
books (isbn PK, title, year, copies, version)
book_authors (book_isbn FK→books ON DELETE CASCADE, author_id FK→authors) PK(book_isbn, author_id)
readers (card_number PK 'R-00000', full_name, category CHECK STUDENT/TEACHER/GUEST)
loans (id PK, book_isbn FK→books, card_number FK→readers, issued_on, due_on, returned_on)
persons (id PK, name, age, inn UNIQUE CHECK 14 цифр)                      ← бывшая users (ЛР 5)
users (id PK, username UNIQUE, password_hash, role CHECK, card_number UNIQUE FK→readers NULL,
       enabled, CHECK (role='READER') = (card_number IS NOT NULL))
refresh_tokens (id PK, user_id FK→users ON DELETE CASCADE, token_hash UNIQUE, expires_at)
sequence reader_card_seq
```

```
readers 1 ──── 0..1 users 1 ──── * refresh_tokens
readers 1 ──── * loans * ──── 1 books * ──── * authors
persons (отдельно, без связей)
```

---

## Глава 14. Конфигурация и переменные окружения

### 14.1. Новые параметры `application.properties`

| Параметр | Значение | Смысл |
|---|---|---|
| `app.jwt.secret` | `${JWT_SECRET}` | ключ HMAC SHA-256, ≥ 32 байт; **без значения по умолчанию** |
| `app.jwt.access-ttl` | `15m` | время жизни access-токена (`Duration`) |
| `app.jwt.refresh-ttl` | `7d` | время жизни refresh-токена |
| `app.admin.username` | `${ADMIN_USERNAME}` | имя администратора, создаваемого при старте |
| `app.admin.password` | `${ADMIN_PASSWORD}` | его пароль (хешируется BCrypt при создании) |

Без любой из трёх переменных приложение не стартует:
`Could not resolve placeholder 'JWT_SECRET' in value "${JWT_SECRET}"`. Это сделано
специально: секрет не может «тихо» взяться из значения по умолчанию в репозитории.
Префикс `app.*` выбран под `@ConfigurationProperties(prefix = "app")` из ЛР 9.

### 14.2. Переменные окружения

| Переменная | Обязательна | Пример (не настоящий) | Описание |
|---|---|---|---|
| `DB_PASSWORD` | нет (есть умолчание из ЛР 4) | — | пароль БД |
| `DB_PORT` | нет (умолчание `6767`) | `5433` | порт PostgreSQL на хосте |
| `JWT_SECRET` | **да** | `openssl rand -base64 48` | ключ подписи JWT, ≥ 32 байт |
| `ADMIN_USERNAME` | **да** | `admin` | имя администратора |
| `ADMIN_PASSWORD` | **да** | — | пароль администратора |

Тесты получают тестовые значения из `maven-surefire-plugin` (`pom.xml`) — к реальному
окружению они отношения не имеют.

---

## Глава 15. Тесты

### 15.1. Классы и количество

| Класс | Тип | Тестов | Что покрывает |
|---|---|---:|---|
| `LibraryServiceTest` | unit + Mockito | 14 | бизнес-правила выдачи (ЛР 5) |
| `BookControllerTest` | `@WebMvcTest` + SecurityConfig | 10 | контроллер книг, ProblemDetail (ЛР 5) |
| `RepositoryTest` | `@DataJpaTest` + Testcontainers | 20 | репозитории, миграции V1–V7 |
| `LibraryApiIntegrationTest` | `@SpringBootTest` + Testcontainers | 24 | сценарии REST ЛР 3–5 под ADMIN |
| `EntitiesValidationTest` | unit | 20 | сущности, в т. ч. `Person` |
| `LibraryLab2Test` | unit | 8 | классы ЛР 2 |
| `LibraryTest` | unit | 5 | классы ЛР 2 |
| `SecurityMatrixTest` | `@SpringBootTest` + Testcontainers | **50** | матрица роль × эндпоинт (задание 8) |
| `AuthIntegrationTest` | `@SpringBootTest` + Testcontainers | **22** | вход, токены, 401/403, владелец, refresh, лимит 72 байт, вставка читателя без merge |
| `JwtRolesConverterTest` | unit | **1** | roles → `ROLE_*` |
| `AdminInitializerTest` | unit + Mockito | **4** | администратор при старте |
| **Итого** | | **178** | было 101, добавлено 77 |

### 15.2. Прогон

```
$ mvn clean verify
[INFO] Tests run: 178, Failures: 0, Errors: 0, Skipped: 0
[INFO] All coverage checks have been met.
[INFO] BUILD SUCCESS
```

Компиляция без предупреждений (`mvn -q compile` ничего не выводит).

### 15.3. Покрытие JaCoCo (`target/site/jacoco/index.html`)

Итог: строки **82,7 %**, инструкции 81,3 %, ветви 70,4 % (порог ЛР 5–9 — 60 % по инструкциям
и ветвям; исключения JaCoCo из ЛР 5 не менялись: DTO, исключения, `config/*`, `LibraryApplication`).

| Пакет | Строки |
|---|---:|
| `kg.course.library.service` (новые сервисы ЛР 6) | 95 % |
| `kg.course.library.repository` | 99 % |
| `kg.course.library.entity` | 93 % |
| `kg.course.library.web` | 90 % |
| `kg.course.library` (сервисы ЛР 4–5 и классы ЛР 2) | 68 % |

`SecurityConfig` и `OpenApiConfig` лежат в `config/*` и исключены из подсчёта настройкой ЛР 5,
но фактически выполняются в каждом `@SpringBootTest`.

---

## Глава 16. Запуск с нуля

```bash
cd ~/Workspace/02_UNIVERSITY_LABS/01_Java_Course/LibraryProject_Lab6/library
export JAVA_HOME=/home/atambek/.jdks/ms-21.0.12.1

# 1) БД
export DB_PASSWORD=<пароль БД>
export DB_PORT=5433            # на этой машине 5432 занят локальным PostgreSQL 16
docker compose up -d

# 2) Секреты (в файлы проекта не записывать)
export JWT_SECRET="$(openssl rand -base64 48)"
export ADMIN_USERNAME=admin
export ADMIN_PASSWORD=<придумайте: ≥ 8 символов, буквы и цифры>

# 3) Тесты + покрытие (Docker нужен для Testcontainers)
mvn clean verify

# 4) Запуск
mvn spring-boot:run
```

> ⚠️ Общий том `library-db-data` в `compose.yaml` используют и ЛР 5, и ЛР 6. Первый запуск ЛР 6
> применит к нему V5–V7 (`users` → `persons`), после чего ЛР 5 на этом томе не стартует
> (`ddl-auto=validate` не найдёт таблицу `users` с ИНН). Для запуска ЛР 5 используйте
> отдельный том или другой `COMPOSE_PROJECT_NAME`.

Адреса:

- REST API: <http://localhost:8080/api/...>
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>

Быстрая проверка:

```bash
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"username":"reader1","password":"Reader2026","fullName":"Читатель Один","category":"STUDENT"}'
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"reader1","password":"Reader2026"}' | jq -r .accessToken)
curl -s localhost:8080/api/me -H "Authorization: Bearer $TOKEN"
```

---

## Глава 17. Известные ограничения и долги

| # | Что | Почему так / что делать |
|---|---|---|
| 1 | Access-токен после logout/отключения пользователя действует до `exp` (≤ 15 мин) | свойство JWT; лечится коротким TTL (сделано) или чёрным списком `jti` |
| 2 | Смена `ADMIN_PASSWORD` не меняет пароль уже созданного админа | `AdminInitializer` создаёт только отсутствующего; смена пароля — отдельная функция |
| 3 | Пароль администратора не проверяется на сложность | приходит из env оператора, не от пользователя |
| 4 | Два одновременных `/refresh` одним токеном: второй может получить 409/500 вместо 401 | гонка на `delete`; для лабы допустимо, решение — `SELECT … FOR UPDATE` |
| 5 | Нет эндпоинтов отключения пользователя и смены пароля | методичкой не требуются; `enabled` уже учитывается при входе и refresh |
| 6 | Просроченные refresh-токены, которые больше не предъявлялись, остаются в БД | нужна плановая очистка (`@Scheduled` появится в ЛР 7) |
| 7 | Общий Docker-том с ЛР 5 (см. главу 16) | разнести тома при необходимости запускать обе лабы |
| 8 | Старые классы ЛР 2 в корне пакета, сервисы ЛР 4–5 в корне пакета | ЛР 10 требует строгих пакетов — решать там (с вопросом пользователю) |
| 9 | Нет Maven Wrapper | нужен к ЛР 9 (Dockerfile) |
| 10 | Скриншот Swagger Authorize не приложен | проверка руками перед защитой (глава 10.3) |
| 11 | `target/` (201 файл) уже отслеживается git с прошлых лаб; `.gitignore` добавлен, но на отслеживаемые файлы не действует | убрать из индекса командой `git rm -r --cached target` — только по решению пользователя |
| 12 | Имена пользователей чувствительны к регистру (`Admin` ≠ `admin`) | решить до ЛР 8: хранить в нижнем регистре или индекс по `lower(username)` |
| 13 | Ротация refresh без обнаружения повторного использования: украденный токен, использованный первым, продолжает цепочку до 7 дней | для лабы допустимо; полноценно — «семейства» токенов и отзыв всей цепочки при повторе |

Замечания `/critique` (2026-12-04) исправлены: лимит пароля в байтах (`@MaxUtf8Bytes`),
вставка читателя без `merge` (`Persistable`), конфликт имени администратора, запасной ответ 401/403,
тест конвертера ролей, `.gitignore`.
