# ЛР 6 — Spring Security и JWT: аутентификация и авторизация

**Курс Java** · Кыргызский государственный технический университет им. И. Раззакова

![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot 4.1.2](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?logo=springboot)
![Spring Security 7.1.2](https://img.shields.io/badge/Spring%20Security-7.1.2-6DB33F?logo=springsecurity)
![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql)
![Tests 178](https://img.shields.io/badge/tests-178%20passed-brightgreen)
![Coverage 82.7%](https://img.shields.io/badge/coverage-82.7%25-brightgreen)

## Содержание

1. [О проекте](#о-проекте)
2. [Что нового в ЛР 6](#что-нового-в-лр-6)
3. [Все возможности системы](#все-возможности-системы)
4. [Технологии и версии](#технологии-и-версии)
5. [Архитектура](#архитектура)
6. [Структура проекта](#структура-проекта)
7. [База данных](#база-данных)
8. [Требования к окружению](#требования-к-окружению)
9. [Запуск с нуля — пошагово](#запуск-с-нуля--пошагово)
10. [Переменные окружения и конфигурация](#переменные-окружения-и-конфигурация)
11. [Адреса](#адреса)
12. [Роли и права доступа](#роли-и-права-доступа)
13. [API](#api)
14. [Формат ошибок](#формат-ошибок)
15. [Тесты](#тесты)
16. [Сценарий проверки лабы](#сценарий-проверки-лабы)
17. [Решение проблем](#решение-проблем)
18. [Документация](#документация)
19. [История лаб](#история-лаб)
20. [Автор](#автор)

---

## О проекте

**«Библиотека»** — REST API для учёта каталога книг, читателей и выдач: выдача и возврат
книг с проверкой бизнес-правил (лимит книг по категории читателя, просрочки, свободные
экземпляры), поиск с пагинацией, отчёты.

**Цель ЛР 6** (из методички): изучить принципы аутентификации и авторизации; научиться
хранить пароли пользователей в защищённом виде; освоить настройку Spring Security для
REST API; научиться выпускать и проверять токены JWT; освоить разграничение доступа на
уровне URL и методов; научиться тестировать правила безопасности.

**Место в цепочке:** основано на ЛР 5 ([`JAVA_LAB_5`](https://github.com/Atambek07/JAVA_LAB_5)),
следующая — ЛР 7 (внешний сервис, многопоточность, файлы, фоновые задачи).

## Что нового в ЛР 6

| Задание | Что сделано | Где в коде | Как проверить |
|---|---|---|---|
| 1. Пользователи и роли | таблица `users` (V6), роли READER / LIBRARIAN / ADMIN, BCrypt, админ из env при старте | `entity/User.java`, `entity/Role.java`, `config/SecurityConfig.java`, `service/AdminInitializer.java` | `AuthIntegrationTest.adminCreatedOnStartup…`, `AdminInitializerTest` |
| 2. Регистрация | `POST /api/auth/register` (читатель + READER в одной транзакции, автономер билета), `POST /api/admin/librarians` | `service/AuthService.java`, `web/AuthController.java`, `web/AdminController.java` | `AuthIntegrationTest.register_*`, `admin_createsLibrarian…` |
| 3. Выпуск токенов | `POST /api/auth/login` → JWT HS256 (15 мин), claims sub/roles/cardNumber/iat/exp | `service/JwtService.java`, `SecurityConfig.jwtEncoder/jwtDecoder` | `AuthIntegrationTest.login_*`, `JwtRolesConverterTest` |
| 4. Правила доступа | STATELESS, Bearer JWT, таблица доступа; `GET /api/me`, `GET /api/me/loans` | `SecurityConfig.apiSecurityFilterChain`, `web/MeController.java` | `SecurityMatrixTest` (50 строк) |
| 5. Защита методов | `@EnableMethodSecurity`, `@PreAuthorize` в `LibraryService`, владелец выдачи через `@loanSecurity.isOwner` | `LibraryService.java`, `service/LoanSecurity.java`, `web/LoanController.java` | `AuthIntegrationTest.reader_seesOwnLoan_butGets403ForForeignLoan` |
| 6. Отказы 401/403 | ProblemDetail для 401 и 403; одинаковый ответ на неверное имя и неверный пароль | `SecurityConfig` (entry point, access denied handler), `web/ApiExceptionHandler.java` | `AuthIntegrationTest.noToken_*`, `expiredToken_*`, `tokenSignedWithForeignKey_*` |
| 7. Документация API | схема `bearerAuth` (HTTP, JWT), кнопка Authorize в Swagger UI | `config/OpenApiConfig.java`, `@SecurityRequirement` на контроллерах | `/v3/api-docs` → `components.securitySchemes.bearerAuth` |
| 8. Тестирование | параметризованная матрица «роль — эндпоинт — код», вход, истёкший токен, чужой ключ, чужая выдача | `src/test/.../security/` | `mvn clean verify` |
| **Доп. задание** | refresh-токен (7 дней, в БД только SHA-256), `POST /api/auth/refresh` (одноразовый), `POST /api/auth/logout` | `entity/RefreshToken.java`, `AuthService.refresh/logout`, `V7__refresh_tokens.sql` | `AuthIntegrationTest.refresh_*`, `logout_*` |

Также: доп. фича ЛР 5 (персоны с ИНН) переехала из таблицы `users` в `persons` (миграция V5),
путь `/api/users` → **`/api/persons`**, доступ только ADMIN.

## Все возможности системы

**ЛР 1–2 — основы Java, коллекции, файлы:** доменные классы (книга, журнал, читатель,
выдача), `Isbn` с проверкой формата (ISBN-10/13, дефисы и пробелы убираются), категории читателей с лимитами и сроками,
импорт каталога из CSV, отчёты (`Library`, `LibraryReports`, `BookCsvImporter`).

**ЛР 3 — REST API:** CRUD книг, регистрация читателей, выдача и возврат книг, DTO и
валидация, ошибки в формате ProblemDetail (RFC 9457), Swagger UI.

**ЛР 4 — PostgreSQL и JPA:** схема и начальные данные через Flyway, сущности JPA, Spring
Data репозитории, отчёты через `JdbcClient`, транзакции, пакетная выдача с полным откатом.

**ЛР 5 — поиск, пагинация, тесты:** пагинация и сортировка (`PageResponse`), динамический
поиск книг и выдач (`Specification`), оптимистическая блокировка (`@Version`), тесты
Mockito / `@WebMvcTest` / `@DataJpaTest` / Testcontainers, JaCoCo ≥ 60 %; доп. фича — персоны с ИНН.

**ЛР 6 — безопасность:** учётные записи и роли, BCrypt, JWT, refresh-токены, правила
доступа по URL и методам, читатель видит только свои данные, 401/403 в ProblemDetail.

## Технологии и версии

Версии — из собранного jar (`target/library-1.0-SNAPSHOT.jar`, `BOOT-INF/lib`).

| Компонент | Версия | Зачем |
|---|---|---|
| Java | 21 | язык, records, pattern matching |
| Spring Boot (`spring-boot-starter-web`) | 4.1.2 | REST API, встроенный Tomcat 11.0.27 |
| `spring-boot-starter-validation` | 4.1.2 | Jakarta Bean Validation для DTO |
| `spring-boot-starter-data-jpa` | 4.1.2 | Spring Data JPA + Hibernate 7.4.13.Final |
| `spring-boot-starter-flyway` + `flyway-database-postgresql` | Flyway 11.10.1 | миграции схемы |
| `postgresql` (JDBC) | 42.7.14 | драйвер PostgreSQL 17 |
| `springdoc-openapi-starter-webmvc-ui` | 3.1.1 | OpenAPI и Swagger UI |
| `spring-boot-starter-security` | Spring Security 7.1.2 | фильтры безопасности, BCrypt, `@PreAuthorize` |
| `spring-boot-starter-oauth2-resource-server` | 7.1.2, Nimbus JOSE+JWT 10.9.1 | выпуск и проверка JWT |
| `spring-boot-starter-webmvc-test` (test) | 4.1.2 | MockMvc, JUnit 5, AssertJ, Mockito |
| `spring-boot-starter-data-jpa-test` (test) | 4.1.2 | `@DataJpaTest` |
| `spring-boot-starter-security-test` (test) | 7.1.2 | `jwt()`, `@WithMockUser` |
| `spring-boot-testcontainers`, `testcontainers-postgresql`, `testcontainers-junit-jupiter` (test) | Testcontainers 2 | PostgreSQL 17 в контейнере для тестов |
| `jacoco-maven-plugin` | 0.8.12 | покрытие, порог 60 % |
| PostgreSQL (Docker) | 17 | база данных |

## Архитектура

```mermaid
flowchart TD
    C[Клиент: curl / Swagger UI] -->|HTTP + Authorization: Bearer JWT| F
    subgraph F[Spring Security FilterChain]
        F1[BearerTokenAuthenticationFilter<br/>JwtDecoder: подпись HS256, exp] --> F2[JwtAuthenticationConverter<br/>roles → ROLE_*]
        F2 --> F3[AuthorizationFilter<br/>правила по URL]
    end
    F -->|401 / 403| E[ApiExceptionHandler<br/>ProblemDetail]
    F3 --> W[web: @RestController + @Valid DTO]
    W -->|@PreAuthorize владелец выдачи| S[сервисы: LibraryService, AuthService …<br/>@PreAuthorize + @Transactional]
    S --> R[repository: Spring Data JPA, JdbcClient]
    R --> DB[(PostgreSQL 17)]
    W -.ошибки.-> E
    S -.ошибки.-> E
```

Путь запроса: фильтры безопасности (токен → роли → правило URL) → контроллер → валидация
DTO (`@Valid`) → сервис (проверка роли `@PreAuthorize`, затем транзакция) → репозиторий →
БД. Любая ошибка на любом шаге превращается в ProblemDetail в `ApiExceptionHandler`.

| Пакет | Назначение |
|---|---|
| `kg.course.library` | `LibraryApplication`, сервисы ЛР 4–5 (`LibraryService`, `PersonService`), исключения, классы ЛР 1–2 |
| `kg.course.library.config` | `SecurityConfig` (безопасность, JWT), `OpenApiConfig` (bearerAuth), `LibraryConfig` (бин `Clock`) |
| `kg.course.library.entity` | JPA-сущности: `Book`, `Author`, `Reader`, `Loan`, `Person`, `User`, `Role`, `RefreshToken` |
| `kg.course.library.repository` | Spring Data репозитории, `Specification`, `ReportRepository` (`JdbcClient`) |
| `kg.course.library.service` | безопасность: `AuthService`, `JwtService`, `DbUserDetailsService`, `AdminInitializer`, `LoanSecurity`, `TokenPair` |
| `kg.course.library.web` | контроллеры, DTO, `ApiExceptionHandler`, `MaxUtf8Bytes` |

## Структура проекта

```
library/
├── pom.xml                         # зависимости, JaCoCo, тестовые env для surefire
├── compose.yaml                    # PostgreSQL 17 (контейнер library-postgres, порт ${DB_PORT:-6767})
├── books.csv                       # каталог для импорта (ЛР 2)
├── README.md
├── docs/lab3 … lab6/               # документация по лабам
└── src/
    ├── main/java/kg/course/library/
    │   ├── LibraryService.java     # книги, читатели, выдачи; @PreAuthorize на изменениях
    │   ├── PersonService.java      # CRUD персон с ИНН (только ADMIN)
    │   ├── config/                 # SecurityConfig, OpenApiConfig, LibraryConfig
    │   ├── entity/                 # JPA-сущности
    │   ├── repository/             # репозитории и спецификации
    │   ├── service/                # аутентификация и JWT (ЛР 6)
    │   └── web/                    # REST-контроллеры, DTO, обработчик ошибок
    ├── main/resources/
    │   ├── application.properties  # БД, JPA, JWT, администратор (секреты — из env)
    │   └── db/migration/V1…V7      # миграции Flyway
    └── test/java/kg/course/library/
        ├── security/               # SecurityMatrixTest, AuthIntegrationTest, JwtRolesConverterTest, AdminInitializerTest
        ├── web/                    # BookControllerTest (@WebMvcTest)
        ├── repository/             # RepositoryTest (@DataJpaTest)
        ├── entity/                 # EntitiesValidationTest
        └── *.java                  # LibraryServiceTest, LibraryApiIntegrationTest, тесты ЛР 2
```

## База данных

```mermaid
erDiagram
    authors ||--o{ book_authors : ""
    books ||--o{ book_authors : ""
    books ||--o{ loans : ""
    readers ||--o{ loans : ""
    readers |o--o| users : "card_number"
    users ||--o{ refresh_tokens : ""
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
            date returned_on "NULL = на руках" }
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

Ограничение `users`: `CHECK ((role = 'READER') = (card_number IS NOT NULL))` — билет есть
только у читателя. Последовательность `reader_card_seq` выдаёт номера билетов при регистрации.

| Миграция | Лаба | Что делает |
|---|---|---|
| `V1__init.sql` | 4 | `authors`, `books`, `book_authors`, `readers`, `loans`, индексы выдач |
| `V2__seed.sql` | 4 | 4 книги, 5 авторов, читатели R-00001…R-00003 |
| `V3__add.sql` | 5 | доп. фича: таблица `users` с ИНН + 2 записи |
| `V4__book_version.sql` | 5 | `books.version` для оптимистической блокировки |
| `V5__rename_users_to_persons.sql` | 6 | `users` → `persons` (с ключами и последовательностью) |
| `V6__auth_users.sql` | 6 | учётные записи `users`, `reader_card_seq` |
| `V7__refresh_tokens.sql` | 6 | `refresh_tokens` |

Следующий свободный номер — **V8**. Применённые миграции не редактируются.

## Требования к окружению

| Что | Проверка |
|---|---|
| JDK 21 | `java -version` → `21…` |
| Maven 3.8+ (wrapper в проекте нет) | `mvn -v` |
| Docker + Docker Compose | `docker --version`, `docker compose version` |
| Docker без sudo (для Testcontainers) | `docker ps` выполняется без ошибки прав |
| `curl`, `jq` (для примеров) | `curl --version`, `jq --version` |

## Запуск с нуля — пошагово

**1. Клонировать**

```bash
git clone git@github.com:Atambek07/JAVA_LAB_6.git
cd JAVA_LAB_6
```

**2. Переменные окружения** (значения придумайте сами, в файлы не записывайте)

```bash
export DB_PASSWORD='<пароль БД>'
export JWT_SECRET="$(openssl rand -base64 48)"      # не короче 32 байт
export ADMIN_USERNAME=admin
export ADMIN_PASSWORD='<≥ 8 символов, буквы и цифры, ≤ 72 байт>'
# export DB_PORT=5433                               # только если порт 6767 занят
```

**3. Поднять PostgreSQL**

```bash
docker compose up -d
docker compose ps        # ожидается: library-postgres … Up … (healthy)
```

**4. Проверить БД**

```bash
docker exec library-postgres pg_isready -U library -d library
# ожидается: /var/run/postgresql:5432 - accepting connections
```

**5. Тесты и покрытие** (Testcontainers поднимет свой PostgreSQL; секреты для тестов задаёт `pom.xml`)

```bash
mvn clean verify
# ожидается: Tests run: 178, Failures: 0 … All coverage checks have been met … BUILD SUCCESS
```

**6. Запуск приложения**

```bash
mvn spring-boot:run
# в логе: Successfully applied 7 migrations … Создан администратор 'admin' … Started LibraryApplication
```

В IntelliJ IDEA: открыть папку `library/`, Run → `LibraryApplication`, в Run Configuration →
Environment variables указать `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_USERNAME`, `ADMIN_PASSWORD`.

**7. Проверить, что всё поднялось**

```bash
curl -s 'localhost:8080/api/books?size=1' | jq .totalElements     # ожидается: 4
curl -s -o /dev/null -w '%{http_code}\n' localhost:8080/api/readers # ожидается: 401 (без токена)
```

## Переменные окружения и конфигурация

| Переменная / параметр | Обязательна | Умолчание | Смысл |
|---|---|---|---|
| `DB_PORT` | нет | `6767` | порт PostgreSQL на хосте (`compose.yaml` и `spring.datasource.url`) |
| `DB_PASSWORD` | нет | значение из ЛР 4 | пароль пользователя `library` в PostgreSQL |
| `JWT_SECRET` → `app.jwt.secret` | **да** | — | ключ HMAC SHA-256 для подписи JWT, ≥ 32 байт; без него старт невозможен |
| `ADMIN_USERNAME` → `app.admin.username` | **да** | — | имя администратора, создаваемого при старте |
| `ADMIN_PASSWORD` → `app.admin.password` | **да** | — | пароль администратора (в БД — только BCrypt-хеш) |
| `app.jwt.access-ttl` | — | `15m` | время жизни access-токена |
| `app.jwt.refresh-ttl` | — | `7d` | время жизни refresh-токена |
| `spring.jpa.hibernate.ddl-auto` | — | `validate` | схему меняет только Flyway |
| `spring.jpa.show-sql` | — | `true` | SQL в логе (доп. задание ЛР 4) |

Профилей Spring пока нет (появятся в ЛР 9).

## Адреса

| Что | Адрес |
|---|---|
| REST API | <http://localhost:8080/api/...> |
| Swagger UI | <http://localhost:8080/swagger-ui.html> |
| OpenAPI JSON | <http://localhost:8080/v3/api-docs> |

Веб-страниц, Actuator и WebSocket в ЛР 6 нет (ЛР 8 и ЛР 9).

## Роли и права доступа

| Запрос | Аноним | READER | LIBRARIAN | ADMIN |
|---|:-:|:-:|:-:|:-:|
| `POST /api/auth/register`, `/login`, `/refresh` | ✅ | ✅ | ✅ | ✅ |
| `POST /api/auth/logout` | 401 | ✅ | ✅ | ✅ |
| Swagger UI, `/v3/api-docs/**` | ✅ | ✅ | ✅ | ✅ |
| `GET /api/books/**` | ✅ | ✅ | ✅ | ✅ |
| `POST/PUT/DELETE /api/books/**` | 401 | 403 | ✅ | ✅ |
| `/api/readers/**` | 401 | 403 | ✅ | ✅ |
| `GET /api/loans/{id}` | 401 | только своя | ✅ | ✅ |
| остальные `/api/loans/**` | 401 | 403 | ✅ | ✅ |
| `/api/reports/**` | 401 | 403 | ✅ | ✅ |
| `/api/admin/**`, `/api/persons/**` | 401 | 403 | 403 | ✅ |
| `/api/me/**` | 401 | ✅ | 403 | 403 |
| остальные пути | 401 | ✅ (404, если пути нет) | ✅ | ✅ |

**Учётные записи.** Готовых демо-учёток в БД нет:

- администратор создаётся при старте из `ADMIN_USERNAME` / `ADMIN_PASSWORD`;
- читатель регистрируется сам: `POST /api/auth/register`;
- библиотекаря создаёт администратор: `POST /api/admin/librarians`.

**Как получить токен:**

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d "{\"username\":\"$ADMIN_USERNAME\",\"password\":\"$ADMIN_PASSWORD\"}" | jq -r .accessToken)
curl localhost:8080/api/readers -H "Authorization: Bearer $TOKEN"
```

В Swagger UI: **Authorize** → вставить `accessToken` (без слова `Bearer`).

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
| GET | `/api/books?q&page&size&sort` | все | — | 200 | 400 (sort не `title`/`year`, size > 100) |
| GET | `/api/books/search?title&author&yearFrom&yearTo&available` | все | — | 200 | 400 |
| GET | `/api/books/{isbn}` | все | — | 200 | 400 (неверный ISBN), 404 |
| POST | `/api/books` | LIBRARIAN, ADMIN | `isbn, title, authors[], year, copies` | 201 | 400, 401, 403, 409 |
| PUT | `/api/books/{isbn}` | LIBRARIAN, ADMIN | `title, year, copies, version` | 200 | 400, 401, 403, 404, 409 |
| DELETE | `/api/books/{isbn}` | LIBRARIAN, ADMIN | — | 204 | 401, 403, 404, 409 |
| GET | `/api/readers` | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| GET | `/api/readers/{cardNumber}` | LIBRARIAN, ADMIN | — | 200 | 401, 403, 404 |
| POST | `/api/readers` | LIBRARIAN, ADMIN | `cardNumber, fullName, category` | 201 | 400, 401, 403, 409 |
| GET | `/api/readers/{cardNumber}/loans` | LIBRARIAN, ADMIN | — | 200 | 401, 403, 404 |
| GET | `/api/loans?cardNumber&status&from&to&page&size` | LIBRARIAN, ADMIN | — | 200 | 400, 401, 403 |
| GET | `/api/loans/{id}` | LIBRARIAN, ADMIN, владелец | — | 200 | 401, 403, 404 |
| POST | `/api/loans` | LIBRARIAN, ADMIN | `cardNumber, isbn` | 201 | 400, 401, 403, 404, 409 |
| POST | `/api/loans/batch` | LIBRARIAN, ADMIN | `cardNumber, isbns[]` | 201 | 400, 401, 403, 404, 409 |
| POST | `/api/loans/{id}/return` | LIBRARIAN, ADMIN | — | 200 | 401, 403, 404, 409 |
| GET | `/api/reports/top?n=5` | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| GET | `/api/reports/by-category` | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| GET | `/api/reports/authors` | LIBRARIAN, ADMIN | — | 200 | 401, 403 |
| GET | `/api/persons?page&size` | ADMIN | — | 200 | 401, 403 |
| GET | `/api/persons/{id}` | ADMIN | — | 200 | 401, 403, 404 |
| POST | `/api/persons` | ADMIN | `name, age, inn` | 201 | 400, 401, 403, 409 |
| PUT | `/api/persons/{id}` | ADMIN | `name, age` | 200 | 400, 401, 403, 404 |
| DELETE | `/api/persons/{id}` | ADMIN | — | 204 | 401, 403, 404 |

Основные сценарии (ответы сняты с работающего приложения; порт 8080 по умолчанию):

```bash
# 1. Регистрация читателя → 201
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"username":"aibek","password":"Reader2026","fullName":"Айбек Токтоматов","category":"STUDENT"}'
# {"id":2,"username":"aibek","role":"READER","cardNumber":"R-00004"}

# 2. Вход → 200
curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"aibek","password":"Reader2026"}'
# {"accessToken":"eyJ…","tokenType":"Bearer","expiresIn":900,"refreshToken":"…","refreshExpiresIn":604800}

# 3. Неверный пароль → 401 (такой же ответ для несуществующего имени)
# {"detail":"Неверное имя пользователя или пароль","instance":"/api/auth/login","status":401,"title":"Unauthorized"}

# 4. Профиль читателя по токену → 200
curl -s localhost:8080/api/me -H "Authorization: Bearer $READER_TOKEN"
# {"cardNumber":"R-00004","fullName":"Айбек Токтоматов","category":"STUDENT"}

# 5. Библиотекарь выдаёт книгу → 201
curl -s -X POST localhost:8080/api/loans -H 'Content-Type: application/json' \
  -H "Authorization: Bearer $LIBRARIAN_TOKEN" -d '{"cardNumber":"R-00004","isbn":"9785446109149"}'

# 6. Читатель запрашивает чужую выдачу → 403
# {"detail":"Недостаточно прав для выполнения операции","instance":"/api/loans/2","status":403,"title":"Forbidden"}

# 7. Обновление токенов → 200; повтор того же refreshToken → 401
curl -s -X POST localhost:8080/api/auth/refresh -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$REFRESH\"}"

# 8. Выход → 204
curl -s -X POST localhost:8080/api/auth/logout -H "Authorization: Bearer $READER_TOKEN"
```

Все эндпоинты с полными ответами (заголовки и тела, включая ошибки) —
[`docs/lab6/API_EXAMPLES.md`](docs/lab6/API_EXAMPLES.md).

## Формат ошибок

Все ошибки — `application/problem+json` (RFC 9457):

```json
{"detail":"Переданные данные не прошли проверку","instance":"/api/auth/register","status":400,
 "title":"Bad Request","errors":[{"field":"password","message":"Пароль: не менее 8 символов, должен содержать буквы и цифры"}]}
```

| Исключение | Код |
|---|---|
| `MethodArgumentNotValidException` (`@Valid`), `IllegalArgumentException` (неверный ISBN, номер билета), `InvalidSortException`, нечитаемый JSON | 400 |
| `AuthenticationException`: нет токена, истёк, чужая подпись, неверный вход, недействительный refresh (+ заголовок `WWW-Authenticate: Bearer`) | 401 |
| `AccessDeniedException`: не та роль, `@PreAuthorize` отказал | 403 |
| `NotFoundException` | 404 |
| `BookUnavailableException`, `LimitExceededException`, `OverdueException`, `IllegalStateException`, `ObjectOptimisticLockingFailureException`, `DataIntegrityViolationException` | 409 |
| любое другое (текст не раскрывается) | 500 |

## Тесты

```bash
mvn clean verify     # тесты + отчёт JaCoCo + проверка порога; нужен Docker (Testcontainers)
```

| Класс | Вид | Тестов | Что проверяет |
|---|---|---:|---|
| `LibraryServiceTest` | unit + Mockito | 14 | бизнес-правила выдачи и возврата |
| `BookControllerTest` | `@WebMvcTest` + SecurityConfig | 10 | контроллер книг, ProblemDetail |
| `RepositoryTest` | `@DataJpaTest` + Testcontainers | 20 | репозитории, миграции V1–V7 |
| `LibraryApiIntegrationTest` | `@SpringBootTest` + Testcontainers | 24 | сценарии REST ЛР 3–5 под ADMIN |
| `EntitiesValidationTest` | unit | 20 | инварианты сущностей |
| `LibraryLab2Test`, `LibraryTest` | unit | 13 | классы ЛР 1–2 |
| `SecurityMatrixTest` | `@ParameterizedTest` + `@CsvSource` | 50 | матрица «роль — эндпоинт — код» |
| `AuthIntegrationTest` | `@SpringBootTest` + настоящие JWT | 22 | вход, токены, 401/403, владелец выдачи, refresh/logout |
| `JwtRolesConverterTest` | unit | 1 | `roles` → `ROLE_*` |
| `AdminInitializerTest` | unit + Mockito | 4 | создание администратора |
| **Итого** | | **178** | |

Покрытие (JaCoCo): строки **82,7 %**, инструкции 81,3 %, ветви 70,4 %; порог — 60 % по
инструкциям и ветвям. Отчёт: `target/site/jacoco/index.html`.

## Сценарий проверки лабы

Нужны запущенное приложение (шаг 6 запуска), `jq` и переменные `ADMIN_USERNAME`/`ADMIN_PASSWORD`.

```bash
B=localhost:8080; J='Content-Type: application/json'
# Задание 1: админ создан при старте — вход работает
ADMIN=$(curl -s -X POST $B/api/auth/login -H "$J" \
  -d "{\"username\":\"$ADMIN_USERNAME\",\"password\":\"$ADMIN_PASSWORD\"}" | jq -r .accessToken)

# Задание 2: регистрация (201, билет R-0000x), слабый пароль (400), повтор имени (409)
curl -s -X POST $B/api/auth/register -H "$J" -d '{"username":"reader1","password":"Reader2026","fullName":"Читатель Один","category":"STUDENT"}'
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/auth/register -H "$J" -d '{"username":"weak1","password":"password","fullName":"X","category":"GUEST"}'
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/auth/register -H "$J" -d '{"username":"reader1","password":"Reader2026","fullName":"X","category":"GUEST"}'
curl -s -X POST $B/api/admin/librarians -H "$J" -H "Authorization: Bearer $ADMIN" -d '{"username":"lib1","password":"Libr2026pass"}'

# Задание 3: вход читателя и библиотекаря, неверный пароль → 401
LOGIN=$(curl -s -X POST $B/api/auth/login -H "$J" -d '{"username":"reader1","password":"Reader2026"}')
READER=$(echo "$LOGIN" | jq -r .accessToken); REFRESH=$(echo "$LOGIN" | jq -r .refreshToken)
LIB=$(curl -s -X POST $B/api/auth/login -H "$J" -d '{"username":"lib1","password":"Libr2026pass"}' | jq -r .accessToken)
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/auth/login -H "$J" -d '{"username":"reader1","password":"Wrong2026"}'

# Задание 4: правила доступа и /api/me
curl -s -o /dev/null -w '%{http_code}\n' $B/api/readers                                   # 401
curl -s -o /dev/null -w '%{http_code}\n' $B/api/readers -H "Authorization: Bearer $READER" # 403
curl -s $B/api/me -H "Authorization: Bearer $READER"                                      # профиль

# Задание 5: своя выдача 200, чужая 403
CARD=$(curl -s $B/api/me -H "Authorization: Bearer $READER" | jq -r .cardNumber)
OWN=$(curl -s -X POST $B/api/loans -H "$J" -H "Authorization: Bearer $LIB" -d "{\"cardNumber\":\"$CARD\",\"isbn\":\"9785446109149\"}" | jq .id)
OTHER=$(curl -s -X POST $B/api/loans -H "$J" -H "Authorization: Bearer $LIB" -d '{"cardNumber":"R-00003","isbn":"9785446111012"}' | jq .id)
curl -s -o /dev/null -w '%{http_code}\n' $B/api/loans/$OWN -H "Authorization: Bearer $READER"    # 200
curl -s -o /dev/null -w '%{http_code}\n' $B/api/loans/$OTHER -H "Authorization: Bearer $READER"  # 403

# Задание 6: испорченная подпись → 401 ProblemDetail
curl -s $B/api/me -H "Authorization: Bearer ${READER%?}x"

# Задание 7: схема bearerAuth в OpenAPI
curl -s $B/v3/api-docs | jq .components.securitySchemes

# Доп. задание: refresh → 200, повтор → 401, logout → 204
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/auth/refresh -H "$J" -d "{\"refreshToken\":\"$REFRESH\"}"
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/auth/refresh -H "$J" -d "{\"refreshToken\":\"$REFRESH\"}"
curl -s -o /dev/null -w '%{http_code}\n' -X POST $B/api/auth/logout -H "Authorization: Bearer $READER"

# Задание 8: mvn clean verify → 178 тестов, BUILD SUCCESS
```

## Решение проблем

| Симптом | Причина и решение |
|---|---|
| `Could not resolve placeholder 'JWT_SECRET'` (или `ADMIN_USERNAME`, `ADMIN_PASSWORD`) при старте | переменная не задана: `export JWT_SECRET=…` и т. д. (раздел «Запуск», шаг 2) |
| `JWT_SECRET должна быть не короче 32 байт` | ключ слишком короткий: `export JWT_SECRET="$(openssl rand -base64 48)"` |
| `ADMIN_USERNAME='…' уже занято учётной записью с ролью READER` | это имя уже занял читатель — задайте другое `ADMIN_USERNAME` |
| `Bind for 0.0.0.0:6767 failed: port is already allocated` | порт занят: `export DB_PORT=5433` и повторить `docker compose up -d` |
| `Connection refused` к БД при старте | контейнер не запущен или ещё не healthy: `docker compose ps`, подождать `(healthy)` |
| ЛР 5 не стартует после запуска ЛР 6 (ошибка проверки Flyway или `Schema validation` по таблице `users`) | том `library-db-data` общий: ЛР 6 применила к нему V5–V7. Для чистой БД — `docker compose down -v` (**удалит данные**) и снова `up -d` |
| `permission denied … /var/run/docker.sock` | пользователь не в группе docker: `sudo usermod -aG docker $USER`, перелогиниться |
| Тесты падают с `Could not find a valid Docker environment` | Testcontainers не видит Docker: запустить Docker, проверить `docker ps` |
| 401 на всех запросах с токеном | токен истёк (15 мин) — новый `POST /api/auth/login` или `/api/auth/refresh` |
| 400 с полем `password` при регистрации кириллицей | пароль длиннее 72 байт UTF-8 (≈ 36 кириллических символов) |

## Документация

| Файл | О чём |
|---|---|
| [`docs/lab6/LAB6_COMPLETE_GUIDE.md`](docs/lab6/LAB6_COMPLETE_GUIDE.md) | полное руководство ЛР 6: по главе на задание, SQL, тесты, решения |
| [`docs/lab6/API_EXAMPLES.md`](docs/lab6/API_EXAMPLES.md) | все эндпоинты с реальными ответами и права доступа |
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

## История лаб

| ЛР | Тема | Репозиторий |
|---|---|---|
| 1–2 | Основы Java, классы и объекты; коллекции, исключения, Stream API, файлы | [`JAVA_LAB_2`](https://github.com/Atambek07/JAVA_LAB_2) |
| 3 | REST API на Spring Boot | [`JAVA_LAB_3`](https://github.com/Atambek07/JAVA_LAB_3) |
| 4 | PostgreSQL: SQL, JDBC и Spring Data JPA | [`JAVA_LAB_4`](https://github.com/Atambek07/JAVA_LAB_4) |
| 5 | Поиск, пагинация и тестирование | [`JAVA_LAB_5`](https://github.com/Atambek07/JAVA_LAB_5) |
| **6** | **Spring Security и JWT** | [`JAVA_LAB_6`](https://github.com/Atambek07/JAVA_LAB_6) |

## Автор

Абдисаламов Атамбек
