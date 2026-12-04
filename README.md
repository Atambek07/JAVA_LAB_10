# 🏛️ Library — Лабораторная работа № 6: Spring Security и JWT

Проект **Library** — лабораторная работа № 6 по курсу Java. Приложение «Библиотека»
на **Spring Boot 4.1.2** с **PostgreSQL 17**, **Flyway**, **Spring Data JPA** и
**Spring Security 7.1.2** (JWT, роли, защита методов).

> **Прошлые лабораторные:** № 5 — пагинация, Specifications, `@Version`, тесты;
> № 4 — PostgreSQL и JPA; № 3 — REST API.

## 📌 Что нового в лабораторной № 6

- учётные записи `users` с ролями **READER / LIBRARIAN / ADMIN**, пароли — только BCrypt-хеш;
- администратор создаётся при старте из `ADMIN_USERNAME` / `ADMIN_PASSWORD`;
- `POST /api/auth/register` — регистрация читателя (билет выдаётся автоматически);
- `POST /api/auth/login` — JWT (HS256, 15 минут) + refresh-токен (7 дней, в БД только хеш);
- `POST /api/auth/refresh` (одноразовый refresh-токен), `POST /api/auth/logout`;
- `POST /api/admin/librarians` — создание библиотекаря (ADMIN);
- `GET /api/me`, `GET /api/me/loans` — данные читателя по токену;
- правила доступа по ролям, `@PreAuthorize` на изменяющих методах, читатель видит только свою выдачу;
- 401/403 в формате ProblemDetail; кнопка **Authorize** в Swagger UI;
- доп. фича ЛР 5 (персоны с ИНН) переехала: `/api/users` → **`/api/persons`**, только ADMIN.

Подробно: [`docs/lab6/LAB6_COMPLETE_GUIDE.md`](docs/lab6/LAB6_COMPLETE_GUIDE.md).

## ⚙️ Требования к окружению

| Компонент | Версия |
|---|---|
| Java | **21** |
| Maven | 3.8.7+ |
| Spring Boot | **4.1.2** |
| PostgreSQL | **17** (Docker) |
| Docker + Docker Compose | любой свежий |

## 🚀 Быстрый старт

```bash
cd library

# 1) База данных для запуска приложения
export DB_PASSWORD=<пароль БД>
# На этой машине порт 5432 занят локальным PostgreSQL 16:
export DB_PORT=5433
docker compose up -d

# 2) Секреты ЛР 6 — обязательны, без них приложение не стартует
export JWT_SECRET="$(openssl rand -base64 48)"   # не короче 32 байт
export ADMIN_USERNAME=admin
export ADMIN_PASSWORD=<≥ 8 символов, буквы и цифры, ≤ 72 байт>

# 3) Полная проверка: тесты + JaCoCo report + check
export JAVA_HOME=/home/atambek/.jdks/ms-21.0.12.1
mvn clean verify

# 4) Запуск приложения
mvn spring-boot:run
```

> **Тесты не требуют `docker compose`:** Testcontainers сам поднимает
> PostgreSQL 17 в отдельном контейнере со случайным портом.
>
> **Порт БД:** по умолчанию `6767` (см. `application.properties` и `compose.yaml`),
> переопределяется `DB_PORT`. Пароль БД, ключ JWT и пароль администратора хранятся
> только в переменных окружения, не в файлах. Тестам секреты не нужны: тестовые
> значения задаёт `maven-surefire-plugin` в `pom.xml`.
>
> ⚠️ Том `library-db-data` общий с ЛР 5: после запуска ЛР 6 (миграции V5–V7) ЛР 5 на нём не стартует.

| Переменная | Обязательна | Назначение |
|---|---|---|
| `DB_PASSWORD` | нет | пароль PostgreSQL |
| `DB_PORT` | нет | порт PostgreSQL на хосте (по умолчанию 6767) |
| `JWT_SECRET` | **да** | ключ подписи JWT (HMAC SHA-256), ≥ 32 байт |
| `ADMIN_USERNAME` | **да** | имя администратора, создаваемого при старте |
| `ADMIN_PASSWORD` | **да** | пароль администратора |

### Вход и токен

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d "{\"username\":\"$ADMIN_USERNAME\",\"password\":\"$ADMIN_PASSWORD\"}" | jq -r .accessToken)
curl localhost:8080/api/readers -H "Authorization: Bearer $TOKEN"
```

В Swagger UI: **Authorize** → вставить `accessToken`.

После запуска:

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI: <http://localhost:8080/v3/api-docs>
- REST API: <http://localhost:8080/api/...>

## 🗃️ База данных и миграции

```bash
docker exec -it library-postgres psql -U library -d library
# история миграций
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
```

Миграции:

| Файл | Назначение |
|---|---|
| `V1__init.sql` | таблицы `books`, `authors`, `book_authors`, `readers`, `loans` |
| `V2__seed.sql` | 4 книги, 5 авторов, 3 читателя |
| `V3__add.sql` | таблица `users` (доп. фича ЛР 5; в ЛР 6 переименована в `persons`) |
| `V4__book_version.sql` | колонка `books.version` для оптимистической блокировки |
| `V5__rename_users_to_persons.sql` | ЛР 6: `users` → `persons`, имя `users` отдано учётным записям |
| `V6__auth_users.sql` | ЛР 6: учётные записи `users` (роль, BCrypt-хеш, билет читателя), `reader_card_seq` |
| `V7__refresh_tokens.sql` | ЛР 6: `refresh_tokens` (SHA-256-хеш, срок действия) |

Следующий свободный номер миграции — **V8**.

Схема применяется автоматически при старте; Hibernate использует
`ddl-auto=validate`.

## ⚒️ Команды Maven

```bash
mvn clean test                    # тесты (Testcontainers, Docker обязателен)
mvn clean verify                  # тесты + JaCoCo report + check (порог 60%)
mvn package -DskipTests           # сборка без тестов
mvn spring-boot:run               # запуск на :8080
```

В проекте нет Maven Wrapper (`mvnw`), используется системный `mvn`.

## 🔌 Основные эндпоинты

Права: 🌐 все, 🔑 любой вошедший, 📗 READER, 📚 LIBRARIAN/ADMIN, 🛡️ ADMIN.

| Метод | Путь | Описание |
|---|---|---|
| `POST` | `/api/auth/register` | 🌐 регистрация читателя |
| `POST` | `/api/auth/login` | 🌐 вход: access- и refresh-токен |
| `POST` | `/api/auth/refresh` | 🌐 новая пара токенов |
| `POST` | `/api/auth/logout` | 🔑 отзыв всех refresh-токенов |
| `POST` | `/api/admin/librarians` | 🛡️ создать библиотекаря |
| `GET` | `/api/me`, `/api/me/loans` | 📗 профиль и выдачи читателя по токену |
| `GET` | `/api/books?page&size&sort&q` | 🌐 список книг с пагинацией; `sort` только `title`/`year` |
| `GET` | `/api/books/search?title&author&yearFrom&yearTo&available` | 🌐 динамический поиск книг |
| `GET/POST/PUT/DELETE` | `/api/books`, `/api/books/{isbn}` | 🌐 чтение, 📚 изменение; `PUT` проверяет `version` |
| `GET/POST` | `/api/readers` | список / регистрация читателя |
| `GET` | `/api/readers/{card}/loans` | активные выдачи читателя |
| `GET` | `/api/loans/{id}` | 📚 или 📗 владелец выдачи |
| `GET` | `/api/loans?cardNumber&status&from&to&page&size` | выдачи с фильтрами и пагинацией |
| `POST` | `/api/loans` | выдача книги |
| `POST` | `/api/loans/{id}/return` | возврат книги |
| `POST` | `/api/loans/batch` | пакетная выдача (одна транзакция, полный откат при сбое) |
| `GET` | `/api/reports/top?n=5` | топ-N популярных книг |
| `GET` | `/api/reports/by-category` | выдачи по категориям |
| `GET` | `/api/reports/authors` | все авторы |
| `GET/POST/PUT/DELETE` | `/api/persons`, `/api/persons/{id}` | 🛡️ CRUD персон с ИНН (доп. фича ЛР 5; до ЛР 6 был `/api/users`) |

Остальные `/api/readers/**`, `/api/loans/**`, `/api/reports/**` — 📚.
Полный список с реальными ответами — [`docs/lab6/API_EXAMPLES.md`](docs/lab6/API_EXAMPLES.md).

Ошибки — `application/problem+json` (RFC 9457); без токена — 401 (`WWW-Authenticate: Bearer`), без прав — 403. Для ошибок валидации
дополнительно приходит свойство `errors` со списком `{field, message}`.

## ✅ Тесты и покрытие

| Класс | Тип | Тестов |
|---|---|---:|
| `LibraryServiceTest` | unit + Mockito | 14 |
| `BookControllerTest` | `@WebMvcTest` | 10 |
| `RepositoryTest` | `@DataJpaTest` + Testcontainers | 20 |
| `LibraryApiIntegrationTest` | `@SpringBootTest` + Testcontainers | 24 |
| `EntitiesValidationTest` | unit | 20 |
| `LibraryLab2Test` | unit | 8 |
| `LibraryTest` | unit | 5 |
| `SecurityMatrixTest` | `@ParameterizedTest` матрица роль × эндпоинт | 50 |
| `AuthIntegrationTest` | настоящие JWT, refresh, 401/403 | 22 |
| `JwtRolesConverterTest`, `AdminInitializerTest` | unit | 5 |
| **Итого** | | **178** |

После `mvn clean verify`:

- `INSTRUCTION` — **81.3%**;
- `BRANCH` — **70.4%**;
- `LINE` — **82.7%**;
- порог JaCoCo (60%) пройден, `BUILD SUCCESS`.

Отчёт: `target/site/jacoco/index.html`.

## 🗂️ Документация

Документы организованы по лабораторным работам в папках `docs/lab3/` … `docs/lab6/`.

| Лабораторная | Документ | Путь |
|---|---|---|
| **№ 6** | 📘 Полный гайд лабораторной № 6 | [`docs/lab6/LAB6_COMPLETE_GUIDE.md`](docs/lab6/LAB6_COMPLETE_GUIDE.md) |
| **№ 6** | 🔌 Все эндпоинты с ответами | [`docs/lab6/API_EXAMPLES.md`](docs/lab6/API_EXAMPLES.md) |
| **№ 6** | ❓ Ответы на контрольные вопросы | [`docs/lab6/LAB6_ANSWERS.md`](docs/lab6/LAB6_ANSWERS.md) |
| **№ 7** | 📙 Handoff для лабораторной № 7 | [`docs/lab6/LAB7_AGENT_HANDOFF.md`](docs/lab6/LAB7_AGENT_HANDOFF.md) |
| **№ 5** | 📘 Полный гайд лабораторной № 5 (MD) | [`docs/lab5/LAB5_COMPLETE_GUIDE.md`](docs/lab5/LAB5_COMPLETE_GUIDE.md) |
| **№ 5** | 📙 Handoff для лабораторной № 5 (из лабы № 4) | [`docs/lab4/LAB5_AGENT_HANDOFF.md`](docs/lab4/LAB5_AGENT_HANDOFF.md) |
| **№ 5** | 10 задач с кодом и объяснением | [`docs/lab5/10_ЗАДАНИЙ_ЛАБА5_С_КОДОМ_И_ОБЪЯСНЕНИЕМ.md`](docs/lab5/10_ЗАДАНИЙ_ЛАБА5_С_КОДОМ_И_ОБЪЯСНЕНИЕМ.md) |
| **№ 5** | Гайд: куда писать код (лаба 5) | [`docs/lab5/КАК_ПИСАТЬ_КОД_ЛАБА5_SPRING_BOOT.md`](docs/lab5/КАК_ПИСАТЬ_КОД_ЛАБА5_SPRING_BOOT.md) |
| **№ 5** | Все задания лабы 5 — куда писать код | [`docs/lab5/ВСЕ_ЗАДАНИЯ_ЛАБА5_КУДА_ПИСАТЬ_КОД.md`](docs/lab5/ВСЕ_ЗАДАНИЯ_ЛАБА5_КУДА_ПИСАТЬ_КОД.md) |
| **№ 5** | Общий гайд: куда писать код | [`docs/lab5/ГАЙД_КУДА_ПИСАТЬ_КОД.md`](docs/lab5/ГАЙД_КУДА_ПИСАТЬ_КОД.md) |
| **№ 4** | 📗 Полный гайд лабораторной № 4 | [`docs/lab4/LAB4_COMPLETE_GUIDE.md`](docs/lab4/LAB4_COMPLETE_GUIDE.md) |
| **№ 4** | 📗 Полный гайд лабораторной № 4 (PDF) | [`docs/lab4/LAB4_COMPLETE_GUIDE.pdf`](docs/lab4/LAB4_COMPLETE_GUIDE.pdf) |
| **№ 4** | Handoff из лабы № 3 → лаба № 4 | [`docs/lab3/LAB4_AGENT_HANDOFF.md`](docs/lab3/LAB4_AGENT_HANDOFF.md) |
| **№ 3** | 📕 Полный гайд лабораторной № 3 | [`docs/lab3/LAB3_COMPLETE_GUIDE.md`](docs/lab3/LAB3_COMPLETE_GUIDE.md) |
| **№ 3** | 📕 Полный гайд лабораторной № 3 (PDF) | [`docs/lab3/LAB3_COMPLETE_GUIDE.pdf`](docs/lab3/LAB3_COMPLETE_GUIDE.pdf) |
| **№ 3** | 🔌 Примеры API (лаба 3) | [`docs/lab3/API_EXAMPLES.md`](docs/lab3/API_EXAMPLES.md) |
