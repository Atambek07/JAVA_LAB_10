# LAB10_AGENT_HANDOFF — передача проекта от ЛР 9 к ЛР 10

Для агента ЛР 10 («итоговый проект: бронирование, штрафы, журнал действий, качество ≥ 70 %, README,
демонстрация»). Сначала прочитайте `~/Workspace/02_UNIVERSITY_LABS/01_Java_Course/AGENT.md` (п. 3, 8, 9, 11).
Факты отделены от предположений; предположения помечены **[предположение]**.

## 1. Текущее состояние

| | |
|---|---|
| Папка ЛР 9 | `/home/atambek/Workspace/02_UNIVERSITY_LABS/01_Java_Course/LibraryProject_Lab9/library` |
| Git | `Atambek07/JAVA_LAB_9`, ветка `main`, всё закоммичено и запушено (коммит на задание) |
| Статус | задания 1–8 и доп. задание сделаны; `/critique` пройден, исправления — `897de1a` |
| Тесты | `./mvnw clean verify` — **335**, все зелёные, BUILD SUCCESS (2026-12-07) |
| Покрытие | строки 86,7 %, инструкции 86,5 %, ветви 73,9 % (порог в `pom.xml` — 60 % инструкций и ветвей; **ЛР 10 требует ≥ 70 % строк** — поднять порог и добавить счётчик LINE) |
| Docker | `docker compose up --build` проверен: app и db healthy, Prometheus собирает, Grafana с панелью; данные переживают `down`/`up`; graceful shutdown проверен |

**Важно про историю git.** 2026-12-07 история `JAVA_LAB_9` на GitHub была переписана (из сообщений
коммитов убраны строки `Co-Authored-By`; содержимое файлов не менялось), с этого дня строки
атрибуции в коммиты не добавляются. Локальная папка ЛР 8 (`LibraryProject_Lab8/library`) после этого
расходится с `origin/main` («впереди 42, позади 42») — её не трогали; ЛР 8 сдана, папку не менять.

## 2. Стек и версии

Java 21 (`JAVA_HOME=/home/atambek/.jdks/ms-21.0.12.1`), Maven Wrapper 3.3.4 → Maven 3.9.11
(`./mvnw`), Spring Boot 4.1.2, Spring Framework 7.0.10, Spring Security 7.1.2, Hibernate 7.4.13,
Hibernate Validator 9.1.5, Flyway 11.10.1, PostgreSQL 17, Micrometer 1.17.2 (+ registry-prometheus),
Tomcat 11.0.27, Thymeleaf 3.1.5, HTMX 2.0.11, `@stomp/stompjs` 7.3.0, Caffeine 3.2.4, springdoc 3.1.1,
Testcontainers 2.0.5, JaCoCo 0.8.12. Образы: `eclipse-temurin:21-jdk` (сборка),
`eclipse-temurin:21-jre-alpine` (итог, **отклонение от методички ЛР 9, согласовано**: Ubuntu-вариант
320 МБ сам по себе), `postgres:17`, `prom/prometheus:v3.5.0`, `grafana/grafana:12.1.1`.

## 3. Окружение на этом компьютере

```bash
cd ~/Workspace/02_UNIVERSITY_LABS/01_Java_Course/LibraryProject_Lab10/library
cp .env.example .env                  # заполнить DB_PASSWORD, JWT_SECRET, ADMIN_PASSWORD, GRAFANA_ADMIN_PASSWORD
docker compose up --build -d          # проект Compose = name в compose.yaml
export JAVA_HOME=/home/atambek/.jdks/ms-21.0.12.1
./mvnw clean verify                   # тестам compose не нужен (Testcontainers)
```

- **`name: library-lab9` в `compose.yaml`** — в ЛР 10 сменить на `library-lab10`: тогда тома новые,
  и «пустая БД через `docker compose up --build`» (демонстрация ЛР 10) получается без `down -v`.
- Тома ЛР 4–8 — `library_library-db-data` (проект `library`, работающий контейнер `library-postgres`
  на 6767) — не трогать.
- После проверки ЛР 9 остались **временные** тома этой сессии: `lab9check_*` (проект `lab9check`,
  остановлен) и `library-lab9_*` (финальная проверка). Удалять — только с согласия пользователя.
- Локальный `.env` ЛР 9 (права 600) — сгенерированные тестовые значения; не копировать в ЛР 10
  (rsync с `--exclude .env`), не читать без нужды.
- В профиле **prod** Actuator — порт **9091**, не опубликован на хост (решение пользователя ЛР 9);
  проверка — `docker compose exec -T app wget -qO- localhost:9091/actuator/health`. В dev Actuator на 8080.
- Локальный DNS хоста не разрешает `openlibrary.org`; DNS Docker разрешает (в контейнере Open Library
  отвечает за ~260 мс). В тестах Open Library не вызывать.
- `.env` подключается Spring как файл свойств (`spring.config.import`), поэтому
  `SPRING_PROFILES_ACTIVE` оттуда **не работает** — только настоящая переменная окружения.

## 4. Схема БД

Миграции без изменений с ЛР 6: V1 init, V2 seed, V3 users (ИНН), V4 books.version,
V5 users→persons, V6 users (учётки) + `reader_card_seq`, V7 refresh_tokens.
**Следующий свободный номер — V8** (бронирования, штрафы, `audit_log` ЛР 10 — V8, V9, …).
Таблицы: `books`, `authors`, `book_authors`, `readers`, `loans`, `persons`, `users`, `refresh_tokens`,
`flyway_schema_history`.

## 5. Пакеты и классы (новое в ЛР 9)

- `config/AppProperties` — `@ConfigurationProperties(prefix="app") @Validated` record: `jwt`, `admin`,
  `openlibrary`, `storage`, `reports`, `notifications`. Регистрируется
  `@EnableConfigurationProperties` на `SecurityConfig`. **Новые параметры ЛР 10** (ставки штрафа?
  срок закрепления брони 3 дня, cron снятия закреплений) — добавлять сюда с ограничениями, а не `@Value`.
  Для модульных тестов — `src/test/.../config/TestAppProperties` (дополнить конструктор).
- `config/SecurityConfig` — API-цепочка теперь и для `/actuator/**`; правило
  `prometheusOnManagementServer` (по `ServletContext`); фильтр `RequestIdFilter.rememberUser()` в обеих
  цепочках.
- `web/RequestIdFilter` — `X-Request-Id` → MDC `requestId`, заголовок, строка журнала
  `kg.course.library.access`. `web/ApiExceptionHandler.handleExceptionInternal` добавляет `requestId` во
  **все** ProblemDetail — новые обработчики ЛР 10 получат его автоматически, если идут через
  `toResponse(...)`/`handleExceptionInternal`.
- `service/LoanMetrics` — Counter/Gauge выдач; `issued()` после commit. Возврат с просрочкой/штрафы ЛР 10
  можно считать там же **[предположение: методичка ЛР 10 метрик не требует]**.
- `service/OpenLibraryHealthIndicator` — составляющая `openLibrary` (кэш 30 с), не входит в readiness.
- `service/OpenLibraryClient` — Timer `library.openlibrary.requests{outcome}`; конструктор принимает
  `MeterRegistry`.
- `BookDetailsService.detailsBatch` переносит MDC в виртуальные потоки — так же делать для новых
  асинхронных задач.

## 6. Неприкасаемые контракты

REST API ЛР 3–8 без изменений (полный список — `docs/lab9/API_EXAMPLES.md`, разделы 1–14); веб-страницы
и WebSocket — разделы 18–21. Новое в ЛР 9 и тоже контракт: заголовок `X-Request-Id` у каждого ответа,
свойство `requestId` в каждом ProblemDetail, `/actuator/**` (health — всем, остальное — ADMIN; в prod
порт 9091; prometheus без токена только на 9091). JSON событий `/topic/loans` —
`{type, loanId, isbn, title, cardNumber}`; `/user/queue/notifications` — `{text, isbn, dueOn}`.

## 7. Тесты

Как в ЛР 8 плюс: `config/AppPropertiesTest` (6, `ApplicationContextRunner`),
`config/ProfilesIntegrationTest` (2 вложенных контекста dev/prod), `web/OperationsIntegrationTest`
(15: Actuator, метрики, requestId, журнал через `OutputCaptureExtension`),
`web/ManagementPortIntegrationTest` (5, RANDOM_PORT + `management.server.port=0`),
`service/OpenLibraryHealthIndicatorTest` (5), `service/LoanMetricsTest` (6). `SecurityMatrixTest` —
73 строки. Новый `@SpringBootTest` с другим набором `@MockitoBean` — это новый контекст и новый
контейнер PostgreSQL (прогон дольше); переиспользовать существующие классы, где можно.
Заглушка `HealthIndicator` в тестах: подменять и `health()`, и `health(boolean)`.

## 8. Особенности, ловушки, долги

- Тесты: в surefire заданы тестовые `JWT_SECRET`, `ADMIN_*`, `DB_PASSWORD` (у `DB_PASSWORD` больше нет
  значения по умолчанию).
- `spring.datasource.hikari.connection-timeout=3000` — число миллисекунд, не `3s` (Hikari не разбирает
  Duration — контекст не стартует).
- `@Size` на секретах в `AppProperties` нельзя: Spring Boot печатает отклонённое значение в отчёт о
  неудачном старте. Длину проверять `@AssertTrue`-методом.
- Плейсхолдеры остались только в атрибутах аннотаций (`@Scheduled(cron=…)`, `@Retryable(delayString=…)`);
  новые расписания ЛР 10 — так же, но значение обязательно описать и проверить в `AppProperties`.
- `/actuator/health` → 503, когда Open Library DOWN; для демонстрации ЛР 10 показывать readiness.
- Долги ЛР 8 (ЛР 10, задание 4 — строгие пакеты, контроллеры не ходят в репозитории):
  `ReportsPageController` и `DueSoonNotifier` используют репозитории напрямую; поиск каталога
  пагинирует в памяти (HHH90003004) и делает N запросов `availableCopies`; `%`/`_` в поиске не
  экранируются; `Thread.sleep(300)` в `WebSocketIntegrationTest.connect`.
- Старые классы ЛР 2 в корне пакета `kg.course.library` (`Library`, `LibraryReports`, `Loan`, `Reader`,
  исключения, `LibraryService`, `PersonService`, `Isbn`, …) — ЛР 10 требует пакетов `entity`,
  `repository`, `service`, `web`, `config`. **Перед удалением/переносом спросить пользователя**
  (AGENT.md п. 9).
- ЛР 10 требует «без предупреждений компилятора» — проверить `./mvnw -q compile` с
  `-Xlint:all` **[предположение: сейчас предупреждений не проверяли]**.

## 9. Что ЛР 10 берёт из этой

| Что из ЛР 9 | Где в ЛР 10 | Состояние |
|---|---|---|
| `docker compose up --build` с пустой БД | демонстрация (задание 6) | готово; сменить `name:` на `library-lab10` |
| Метрики и health | часть демонстрации | готово (порт 9091 — через `docker compose exec`) |
| `requestId` в ProblemDetail | все новые эндпоинты (брони, штрафы, журнал) | готово автоматически через `ApiExceptionHandler` |
| `AppProperties` | параметры броней/штрафов/расписаний | готово, расширять |
| Личная очередь WebSocket (ЛР 8) | уведомление о закреплении брони | готово |
| `LoanMetrics` | — | можно расширить |
| Порог JaCoCo | ≥ 70 % строк | сейчас 60 % инструкций/ветвей — поднять |
| README по 22 разделам | задание 5 ЛР 10 | README ЛР 9 — образец |

## 10. Правила для агента ЛР 10

1. Перенос по AGENT.md п. 6 (`rsync` с `--exclude target --exclude '.~lock.*' --exclude storage
   --exclude .handoffs --exclude LOGS.md --exclude .env`), origin → `JAVA_LAB_10`.
2. До изменений — `./mvnw clean verify` (ожидается 335 зелёных).
3. Контракты п. 6 не менять; новые пути — осознанно в обе цепочки безопасности и в `SecurityMatrixTest`.
4. Миграции — с V8. Секреты только из env; новые параметры — в `AppProperties` и `.env.example`.
5. Коммит на задание, только при зелёном `./mvnw clean test` (внутри `if …; then git commit`), push без
   `--force`, без строк `Co-Authored-By`.
6. Неясное — спросить пользователя (AGENT.md п. 0).

## 11. Документация

- `docs/lab9/LAB9_COMPLETE_GUIDE.md` — руководство ЛР 9 (по главе на задание)
- `docs/lab9/API_EXAMPLES.md` — все эндпоинты, Actuator, журнал, веб-страницы с реальными ответами
- `docs/lab9/LAB9_ANSWERS.md` — ответы на контрольные вопросы
- `docs/lab9/LAB10_AGENT_HANDOFF.md` — этот файл
- `docs/lab3` … `docs/lab8` — прошлые лабы; `README.md` — обзор, запуск, сценарий проверки
