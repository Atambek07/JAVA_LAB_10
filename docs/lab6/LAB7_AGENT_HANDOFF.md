# LAB7_AGENT_HANDOFF — передача проекта от ЛР 6 к ЛР 7

Для агента, который будет делать ЛР 7 («внешний сервис, кэш, многопоточность, файлы,
расписание, `@Async`»). Сначала прочитайте `~/Workspace/02_UNIVERSITY_LABS/01_Java_Course/AGENT.md`
(п. 3 — порядок работы, п. 8 — карта лаб, п. 9 — ловушки). Факты отделены от предположений;
предположения помечены **[предположение]**.

## 1. Текущее состояние

| | |
|---|---|
| Папка ЛР 6 | `/home/atambek/Workspace/02_UNIVERSITY_LABS/01_Java_Course/LibraryProject_Lab6/library` |
| Статус | все задания ЛР 6 и доп. задание сделаны, замечания `/critique` исправлены; `mvn clean verify` — BUILD SUCCESS (2026-12-04) |
| Тесты | **178**, все зелёные (было 101 в ЛР 5) |
| Покрытие JaCoCo | строки 82,7 %, инструкции 81,3 %, ветви 70,4 % (порог 60 % по инструкциям и ветвям) |
| Ручная проверка | 24 запроса ЛР 6 + 33 запроса старых эндпоинтов curl'ом на работающем jar — `docs/lab6/API_EXAMPLES.md` |
| Git | `library/` — репозиторий `Atambek07/JAVA_LAB_6` (origin), ветка `main`. ЛР 6 закоммичена по заданиям (Conventional Commits, AGENT.md п. 11.2) и запушена; `target/`, `.idea/`, `*.iml` в git не входят (`.gitignore`) |

ЛР 7 делается в новой папке `LibraryProject_Lab7/` (перенос — AGENT.md п. 6). `LibraryProject_Lab6/` после переноса не менять.

## 2. Стек и точные версии

Java 21 (`JAVA_HOME=/home/atambek/.jdks/ms-21.0.12.1`), Maven 3.8+ (системный, **wrapper нет**),
Spring Boot 4.1.2, Spring Framework 7.0.10, Spring Security 7.1.2, Nimbus JOSE+JWT 10.9.1,
Hibernate 7.4.13.Final, Flyway 11.10.1, PostgreSQL 17 (Docker), PostgreSQL JDBC 42.7.14,
springdoc-openapi 3.1.1, Tomcat 11.0.27, JaCoCo 0.8.12, Testcontainers (артефакты
`testcontainers-postgresql`, `testcontainers-junit-jupiter`).
В classpath две версии Jackson (2.21.7 и 3.1.7) — Boot 4 по умолчанию Jackson 3.

## 3. Как поднять окружение на этом компьютере

```bash
cd ~/Workspace/02_UNIVERSITY_LABS/01_Java_Course/LibraryProject_Lab6/library
export JAVA_HOME=/home/atambek/.jdks/ms-21.0.12.1
export DB_PASSWORD=<…>  DB_PORT=5433          # 5432 занят локальным PostgreSQL 16
export JWT_SECRET="$(openssl rand -base64 48)" # ≥ 32 байт, обязательно
export ADMIN_USERNAME=admin ADMIN_PASSWORD=<≥8, буквы и цифры>   # обязательно
docker compose up -d
mvn clean verify       # тестам compose не нужен: Testcontainers + env из surefire в pom.xml
mvn spring-boot:run    # :8080, Swagger /swagger-ui.html
```

Факты об окружении:

- `application.properties`: `spring.datasource.url=jdbc:postgresql://localhost:${DB_PORT:6767}/library`
  — умолчание порта 6767 (в README ЛР 5 ошибочно было написано 5432).
- Без `JWT_SECRET`, `ADMIN_USERNAME`, `ADMIN_PASSWORD` приложение **не стартует** (нет умолчаний — так задумано).
- Контейнер `library-postgres` и том `library-db-data` общие для ЛР 5 и 6. Запуск ЛР 6
  применяет V5–V7 к тому; после этого ЛР 5 на нём не стартует. На момент передачи в
  `library-postgres` применены только V1–V2 (по состоянию на 2026-12-04, ЛР 6 к нему не запускалась).
- Ручные проверки делались на **временном** контейнере (`docker run --rm … -p 55434:5432 postgres:17`), уже удалён.
- Порт 5434 на машине занят чем-то другим.

## 4. Схема БД

Применённые миграции (папка `src/main/resources/db/migration`):

| № | Файл | Содержание |
|---|---|---|
| V1 | `V1__init.sql` | `authors`, `books`, `book_authors`, `readers`, `loans` |
| V2 | `V2__seed.sql` | 4 книги, 5 авторов, читатели R-00001…R-00003 |
| V3 | `V3__add.sql` | доп. фича ЛР 5: `users` с ИНН |
| V4 | `V4__book_version.sql` | `books.version` |
| V5 | `V5__rename_users_to_persons.sql` | `users` → `persons` (+ ограничения и sequence) |
| V6 | `V6__auth_users.sql` | учётные записи `users`, sequence `reader_card_seq` |
| V7 | `V7__refresh_tokens.sql` | `refresh_tokens` |

**Следующий свободный номер — V8.** Применённые миграции не редактировать.

Таблицы и ограничения:

- `books(isbn PK varchar(13), title, year ≥ 1450, copies ≥ 1, version)`
- `authors(id PK, name UNIQUE)`, `book_authors(book_isbn FK ON DELETE CASCADE, author_id FK)`
- `readers(card_number PK 'R-\d{5}', full_name, category STUDENT|TEACHER|GUEST)`
- `loans(id PK, book_isbn FK, card_number FK, issued_on, due_on ≥ issued_on, returned_on)`, индексы по `card_number`, `book_isbn`
- `persons(id PK, name, age, inn UNIQUE 14 цифр)`
- `users(id PK, username UNIQUE ≤50, password_hash, role READER|LIBRARIAN|ADMIN, card_number UNIQUE FK→readers, enabled; CHECK (role='READER') = (card_number IS NOT NULL))`
- `refresh_tokens(id PK, user_id FK→users ON DELETE CASCADE, token_hash varchar(64) UNIQUE, expires_at timestamptz)`

## 5. Пакеты и классы

```
kg.course.library
├── LibraryApplication
├── LibraryService          — книги, читатели, выдачи; @PreAuthorize(STAFF) на 7 изменяющих методах
├── PersonService           — CRUD persons; @PreAuthorize ADMIN на изменяющих методах (чтение — по URL-правилу /api/persons/** ADMIN)
├── *Exception              — NotFound(404), BookUnavailable/LimitExceeded/Overdue(409), InvalidRefreshToken(401)…
├── ReaderCategory, Isbn, BookStat
├── BookCsvImporter, ImportResult, ImportedBook  — импорт CSV ЛР 2 (пригодится для POST /api/books/import в ЛР 7)
├── Library, LibraryReports, Loan, Reader, Book, … — старые классы ЛР 2 (не удалять без вопроса, AGENT.md п. 9)
├── config/     LibraryConfig (бин Clock), SecurityConfig, OpenApiConfig
├── entity/     Book, Author, Reader (implements Persistable — save нового = INSERT), Loan, Person, User, Role, RefreshToken
├── repository/ BookRepository, AuthorRepository, ReaderRepository (+nextCardSequence), LoanRepository,
│               BookSpecifications, LoanSpecifications, ReportRepository (JdbcClient), PersonRepository,
│               UserRepository, RefreshTokenRepository
├── service/    AuthService, JwtService, TokenPair, DbUserDetailsService, AdminInitializer, LoanSecurity
└── web/        BookController, ReaderController, LoanController, ReportController, PersonsController,
                AuthController, AdminController, MeController, ApiExceptionHandler, DTO (*Request/*Response, PageResponse)
```

Безопасность (`config/SecurityConfig`): одна `SecurityFilterChain` **без `securityMatcher`**
(в ЛР 8 нужно добавить `securityMatcher("/api/**")` и `@Order` — AGENT.md п. 8, ЛР 8 п. 5),
STATELESS, CSRF игнорируется для `/api/**`, resource server JWT, 401/403 делегируются в
`ApiExceptionHandler` через `handlerExceptionResolver`.

## 6. Неприкасаемые контракты REST API и правила доступа

Полный список с ответами — `docs/lab6/API_EXAMPLES.md`. Кратко:

| Запрос | Доступ |
|---|---|
| `POST /api/auth/register`, `/login`, `/refresh` | все |
| `POST /api/auth/logout` | аутентифицированные |
| Swagger UI, `/v3/api-docs/**`, `/error` | все |
| `GET /api/books/**` | все |
| `POST/PUT/DELETE /api/books/**` | LIBRARIAN, ADMIN |
| `GET /api/loans/{id}` | LIBRARIAN, ADMIN, владелец (`@loanSecurity.isOwner`) |
| `/api/readers/**`, `/api/loans/**`, `/api/reports/**` | LIBRARIAN, ADMIN |
| `/api/admin/**`, `/api/persons/**` | ADMIN |
| `/api/me/**` | READER |
| остальное | аутентифицированные |

Форматы: списки книг/выдач — `PageResponse` (`content`, `page`, `size`, `totalElements`, `totalPages`);
ошибки — `application/problem+json` с `type/title/status/detail/instance` (+ `errors` для валидации);
401 — с `WWW-Authenticate: Bearer`. Вход: `{accessToken, tokenType:"Bearer", expiresIn:900, refreshToken, refreshExpiresIn:604800}`.

**Для ЛР 7** новые эндпоинты попадают в правила так: `GET /api/books/{isbn}/details`,
`GET …/cover` — уже открыты (`GET /api/books/**`); `POST /api/books/details/batch`,
`PUT/DELETE …/cover`, `POST /api/books/import` — уже только LIBRARIAN/ADMIN (`/api/books/**`).
**[предположение]** `POST /api/books/details/batch` только читает данные — уточнить у пользователя,
не открыть ли его всем (правило методом POST сейчас требует персонал).
`GET /api/reports/views`, `/api/reports/files/**` — уже LIBRARIAN/ADMIN.

## 7. Тесты

| Класс | Тестов | Покрывает |
|---|---:|---|
| `LibraryServiceTest` | 14 | unit, Mockito, бизнес-правила |
| `web/BookControllerTest` | 10 | `@WebMvcTest(BookController)` + `@Import(SecurityConfig)` + `@WithMockUser(LIBRARIAN)` + `@MockitoBean UserDetailsService` |
| `repository/RepositoryTest` | 20 | `@DataJpaTest` + Testcontainers; **проверяет точное число миграций (7)** — при V8 обновить |
| `LibraryApiIntegrationTest` | 24 | `@SpringBootTest` + Testcontainers, `@WithMockUser(roles="ADMIN")` на классе, `@DirtiesContext` после каждого теста, `TestClockConfig` (2026-03-20) |
| `entity/EntitiesValidationTest` | 20 | unit сущностей |
| `LibraryLab2Test`, `LibraryTest` | 8 + 5 | классы ЛР 2 |
| `security/SecurityMatrixTest` | 50 | матрица роль × эндпоинт (`jwt()`), seed V2; **новые эндпоинты ЛР 7 добавить строками** |
| `security/AuthIntegrationTest` | 22 | настоящие JWT: вход, 401 (нет/истёк/чужой ключ/мусор), владелец выдачи, refresh/logout, лимит пароля 72 байт, вставка Reader без merge |
| `security/JwtRolesConverterTest` | 1 | roles → ROLE_* (+ FACTOR_BEARER от Spring Security 7) |
| `security/AdminInitializerTest` | 4 | админ при старте; падение, если имя занято не-админом |

`src/test/resources` нет. Тестовые env (`JWT_SECRET`, `ADMIN_*`) — в `pom.xml` → `maven-surefire-plugin` → `environmentVariables`.

## 8. Известные особенности, ловушки, долги

- Новый `@WebMvcTest` контроллера должен делать `@Import(SecurityConfig.class)` и мокать
  `UserDetailsService`, иначе в срезе работает дефолтная безопасность Boot (CSRF, всё закрыто).
- Тесты, которые вызывают изменяющие методы `LibraryService` напрямую (не через MockMvc),
  требуют аутентификации в контексте: `@WithMockUser(roles = "LIBRARIAN")`.
  Это касается и фоновых задач ЛР 7: **`@Scheduled` и `@Async` выполняются без `SecurityContext`**
  — если они вызовут метод с `@PreAuthorize`, будет `AuthenticationCredentialsNotFoundException`.
  Отчёт о просрочках (`overdueLoans`) — метод чтения без `@PreAuthorize`, проблем нет.
- `Clock`: бизнес-даты — через бин `Clock` (в тестах `Clock.fixed` на 2026-03-20). JWT использует
  `Instant.now()` намеренно (иначе токены в тестах сразу просрочены).
- `ApiExceptionHandler` ловит `Exception` → 500. Новые исключения ЛР 7 (502/504/413/415)
  нужно обрабатывать явными `@ExceptionHandler`, иначе превратятся в 500.
- Ограничения ЛР 6 (`LAB6_COMPLETE_GUIDE.md`, глава 17): access-токен живёт до `exp` после logout;
  просроченные refresh-токены не чистятся — **в ЛР 7 появится `@EnableScheduling`, можно добавить
  очистку** (не требование методички); гонка двух одновременных `/refresh`.
- Maven Wrapper отсутствует (нужен к ЛР 9).
- `Reader` реализует `Persistable`: `readerRepository.save(new Reader(...))` с существующим номером
  теперь падает (INSERT), а не обновляет. Для изменения читателя загружайте его из БД.
- Spring Security 7 добавляет к полномочиям `FACTOR_BEARER` — не удивляться в тестах `getAuthorities()`.
- Пароль ограничен 72 байтами UTF-8 (`@MaxUtf8Bytes`), не символами.
- Имена пользователей чувствительны к регистру — решить до ЛР 8 (критика, глава 17 руководства).
- Внешний сервис Open Library в тестах не дёргать (AGENT.md п. 9).

## 9. Что следующая лаба берёт из этой

| Что из ЛР 6 | Где в ЛР 7+ | Состояние |
|---|---|---|
| Роли и правила доступа | правила для новых эндпоинтов ЛР 7 (см. п. 6); веб-цепочка ЛР 8 повторяет таблицу | готово |
| `JWT_SECRET`, `app.jwt.access-ttl`, `app.jwt.refresh-ttl` | `AppProperties` ЛР 9 (`app.*` префикс выбран под это) | через `@Value`, перевести в ЛР 9 |
| `ADMIN_USERNAME`/`ADMIN_PASSWORD` | `.env.example` ЛР 9, демо ЛР 10 | готово |
| Таблица `users` | `USER_CREATED` в журнале ЛР 10 | готово |
| `/api/me/**` | `/api/me/reservations` в ЛР 10 | готово |
| `/api/admin/**` | `/api/admin/audit` в ЛР 10 | готово |
| ProblemDetail 401/403 | все новые эндпоинты | готово |

## 10. Жёсткие правила для агента ЛР 7

1. Работать в `LibraryProject_Lab7/library`, папку ЛР 6 не трогать.
2. Перед изменениями — `mvn clean verify` (ожидается 178 зелёных).
3. Контракты из п. 6 не менять; новые эндпоинты — в `SecurityConfig` и строками в `SecurityMatrixTest`.
4. Новые миграции — с V8.
5. Секреты только из env; в код, документацию и handoff — без реальных значений.
6. Не коммитить без просьбы; `docker compose down -v` — только по просьбе.
7. Всё неясное — спросить пользователя (AGENT.md п. 0).

## 11. Документация

- `docs/lab6/LAB6_COMPLETE_GUIDE.md` — полное руководство ЛР 6
- `docs/lab6/API_EXAMPLES.md` — все эндпоинты с реальными ответами
- `docs/lab6/LAB6_ANSWERS.md` — ответы на контрольные вопросы
- `docs/lab6/LAB7_AGENT_HANDOFF.md` — этот файл
- `docs/lab5/LAB5_COMPLETE_GUIDE.md`, `docs/lab4/*`, `docs/lab3/*` — прошлые лабы
- `README.md` — запуск и обзор
