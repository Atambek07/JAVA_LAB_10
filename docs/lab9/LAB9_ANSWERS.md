# LAB9_ANSWERS — ответы на контрольные вопросы ЛР 9

Ответы опираются на код этого проекта (`LibraryProject_Lab9/library`). Пути даны от корня проекта.

---

## 1. Чем образ Docker отличается от контейнера?

**Образ** — неизменяемый шаблон: набор слоёв файловой системы (каждая инструкция `COPY`/`RUN` в
`Dockerfile` даёт слой) и метаданные запуска (`ENTRYPOINT`, `ENV`, `USER`, `EXPOSE`). Образ
хранится в локальном хранилище Docker под именем и тегом и сам по себе ничего не выполняет.

**Контейнер** — запущенный экземпляр образа: поверх слоёв образа (только чтение) добавляется
тонкий записываемый слой, создаётся изолированное окружение (процессы, сеть, файловая система),
и запускается процесс из `ENTRYPOINT`. Из одного образа можно запустить сколько угодно контейнеров;
при удалении контейнера его записываемый слой пропадает, поэтому постоянные данные выносятся в тома.

В проекте:

- образ `library-app:latest` собирается из `Dockerfile` (`docker compose build app`), 289 МБ;
- контейнер — `library-app-1` (имя по умолчанию `<проект>-app-1`), создаётся `docker compose up`;
- данные, которые должны пережить пересоздание контейнера, лежат в именованных томах
  `library-db-data` (PostgreSQL) и `library-storage` (обложки и отчёты ЛР 7) — `compose.yaml`.

Проверка: `docker compose down` удаляет контейнеры, но не тома; после `docker compose up` обложка,
загруженная до остановки, отдаётся с кодом 200 (см. `LAB9_COMPLETE_GUIDE.md`, глава 4).

## 2. Для чего используется многоэтапная сборка образа? Как разбиение на слои ускоряет повторную сборку?

**Многоэтапная сборка** — несколько `FROM` в одном `Dockerfile`. В проекте:

1. этап `build` на `eclipse-temurin:21-jdk` — полный JDK и Maven Wrapper (`./mvnw package -DskipTests`);
2. итоговый этап на `eclipse-temurin:21-jre-alpine` — только JRE и собранное приложение
   (`COPY --from=build ...`).

В итоговый образ не попадают JDK, Maven, исходники, кэш зависимостей `~/.m2` и каталог `target`.
Образ меньше (289 МБ против 477 МБ одного только `21-jdk`), в нём меньше программ, которые можно
использовать при атаке, и он быстрее скачивается на сервер.

**Слои.** Docker кэширует результат каждой инструкции и переиспользует его, пока не изменились
входные данные инструкции и все предыдущие слои. Поэтому порядок такой:

- этап сборки: сначала `COPY mvnw pom.xml` + `dependency:go-offline` (слой с зависимостями меняется
  только при правке `pom.xml`), потом `COPY src` + `package`;
- итоговый этап: jar раскладывается командой
  `java -Djarmode=tools -jar app.jar extract --layers --launcher` на четыре каталога и копируется
  от редко меняющихся к часто меняющимся: `dependencies` → `spring-boot-loader` →
  `snapshot-dependencies` → `application`.

После правки одного класса меняется только слой `application` (≈ 0,5 МБ); слой `dependencies`
(≈ 69 МБ) берётся из кэша, и сервер, на который отправляется образ, тоже скачивает только изменившийся
слой. Замер в проекте: первая сборка — **211 с**, повторная после изменения одного класса
(`AppProperties`) — **12,6 с** (из них 10,5 с — компиляция в `./mvnw package`, остальные шаги `CACHED`).

## 3. Почему приложение в контейнере не запускается от имени пользователя root?

Пользователь `root` внутри контейнера — тот же `uid 0`, что и на хосте (если не включено
переназначение пространств имён). Если злоумышленник выполнит код в приложении (уязвимость в
библиотеке, загрузка файлов), то от имени root он сможет менять любые файлы образа и томов, ставить
программы, а при ошибке конфигурации (смонтированный сокет Docker, привилегированный режим, уязвимость
ядра) — выйти на хост. Принцип наименьших привилегий: процесс получает только нужные права.

В проекте (`Dockerfile`):

```dockerfile
RUN addgroup -S -g 10001 spring \
    && adduser -S -D -H -u 10001 -G spring -s /sbin/nologin spring \
    && mkdir -p /app/storage && chown spring:spring /app/storage
...
USER spring:spring
```

Файлы приложения принадлежат `root` и только читаются; пользователь `spring` (uid 10001, без
оболочки входа) может писать лишь в `/app/storage` — туда смонтирован том обложек и отчётов.
Проверка: `docker run --rm --entrypoint id library-app` → `uid=10001(spring) gid=10001(spring)`.

## 4. Чем `depends_on` без условия отличается от `depends_on` с условием `service_healthy`?

- **Без условия** (`depends_on: [db]` или `condition: service_started`) Compose лишь запускает
  контейнер `db` раньше `app`. Контейнер «запущен», как только стартовал процесс `postgres`, но
  PostgreSQL ещё несколько секунд инициализирует каталог данных и не принимает подключения.
  Приложение в это время пытается выполнить миграции Flyway и падает с `Connection refused`.
- **С условием `service_healthy`** Compose ждёт, пока healthcheck сервиса `db` вернёт успех, и только
  потом создаёт `app`. Healthcheck в `compose.yaml`:

  ```yaml
  healthcheck:
    test: ["CMD-SHELL", "pg_isready -U ${POSTGRES_USER:-library} -d ${POSTGRES_DB:-library}"]
    interval: 5s
    timeout: 5s
    retries: 12
  ```

  `pg_isready` возвращает 0, когда сервер принимает подключения.

Так же устроена цепочка мониторинга: `prometheus` ждёт `app` в состоянии healthy (healthcheck
`app` — проба `/actuator/health/readiness` на порту 9091).

## 5. Почему секреты передаются через переменные окружения, а не хранятся в `application.properties`?

`application.properties` лежит в git (в публичном репозитории `JAVA_LAB_9`) и внутри jar/образа:
секрет оттуда видит любой, у кого есть исходники или образ, и он остаётся в истории git навсегда.
К тому же у каждой среды (ноутбук, тестовый сервер, prod) свои пароли — значения не должны зашиваться
в сборку.

В проекте в `application.properties` только ссылки: `app.jwt.secret=${JWT_SECRET:}`,
`app.admin.password=${ADMIN_PASSWORD:}`, `spring.datasource.password=${DB_PASSWORD:secret}`.
Значения приходят из окружения: Compose читает `.env` (`env_file` сервиса `app` и подстановка
`${DB_PASSWORD:?...}` для `db`). `.env` перечислен в `.gitignore` и `.dockerignore`, в репозитории —
только `.env.example` с пустыми значениями и описанием каждой переменной.

Пустое или слишком короткое значение ловит `AppProperties` (`@NotBlank`, `@AssertTrue` на длину
секрета): приложение не стартует и называет параметр, но не печатает само значение секрета.

## 6. Для чего используются профили Spring? Как определяется итоговое значение параметра, заданного в нескольких местах?

**Профиль** — именованный набор настроек для определённой среды. В проекте:

- `application-dev.properties` — SQL в журнал, `DEBUG` для `kg.course.library`, Swagger включён,
  кэш шаблонов Thymeleaf выключен;
- `application-prod.properties` — без SQL, `INFO`, Swagger и `/v3/api-docs` выключены, JSON-журнал
  ECS, Actuator на порту управления 9091, открыт `prometheus`.

Профиль выбирается переменной `SPRING_PROFILES_ACTIVE` (в контейнере `prod` — `Dockerfile` и
`compose.yaml`); без неё действует `spring.profiles.default=dev`.

**Порядок старшинства** (Spring Boot, от слабого к сильному, перечислены используемые в проекте):

1. `application.properties` внутри jar;
2. `application-{profile}.properties` внутри jar (перекрывает общий файл);
3. файл `.env`, подключённый `spring.config.import=optional:file:.env[.properties]` (при запуске
   на хосте);
4. переменные окружения ОС (`APP_STORAGE_DIR`, `SPRING_DATASOURCE_URL`, …; ослабленная привязка:
   `SPRING_DATASOURCE_URL` → `spring.datasource.url`);
5. системные свойства Java (`-D...`);
6. аргументы командной строки (`--server.port=...`).

Побеждает источник с наибольшим приоритетом. Пример: `management.endpoints.web.exposure.include`
в `application.properties` — `health,info,metrics`, в `application-prod.properties` —
`health,info,metrics,prometheus`; в контейнере (prod) действует второе значение.
`spring.datasource.url` из файла (`localhost:${DB_PORT:6767}`) в контейнере перекрывает переменная
окружения `SPRING_DATASOURCE_URL=jdbc:postgresql://db:5432/library` из `compose.yaml`.

## 7. Чем проверка работоспособности (liveness) отличается от проверки готовности (readiness)?

- **Liveness** («жив ли процесс») — `/actuator/health/liveness`. Отрицательный ответ означает, что
  приложение сломано безвозвратно (например, взаимная блокировка) и его надо **перезапустить**.
  Внешние зависимости сюда не включают: если упала БД, перезапуск приложения не поможет, а только
  умножит нагрузку.
- **Readiness** («готов ли принимать запросы») — `/actuator/health/readiness`. Отрицательный ответ
  означает «временно не направлять трафик» (идёт старт, прогрев, остановка, нет БД). Процесс не
  перезапускают, а исключают из балансировки до восстановления.

В проекте (`application.properties`):

```properties
management.endpoint.health.probes.enabled=true
management.endpoint.health.group.readiness.include=readinessState,db
```

Readiness = состояние приложения + БД. Индикатор `OpenLibraryHealthIndicator` в readiness **не
входит**: недоступность внешнего сервиса не должна выключать каталог, выдачи и веб-интерфейс.
Тест `OperationsIntegrationTest.openLibraryDown_overallDown_butReadinessUp`: Open Library `DOWN` →
общий `/actuator/health` 503, а `readiness` и `liveness` 200 `UP`. Healthcheck сервиса `app`
в Compose обращается к readiness. При корректной остановке Spring Boot сам переводит readiness в
`REFUSING_TRAFFIC`.

## 8. Чем отличаются метрики типов Counter, Gauge и Timer?

| Тип | Что хранит | Как меняется | Пример в проекте |
|---|---|---|---|
| **Counter** | накопленное число событий | только растёт (`increment()`), сбрасывается при перезапуске | `library.loans.issued{category}`, `library.loans.rejected{reason}` — `service/LoanMetrics` |
| **Gauge** | текущее значение величины | вычисляется функцией в момент чтения, может расти и падать | `library.loans.active` — `LoanRepository.countByReturnedOnIsNull()` при каждом чтении |
| **Timer** | число измерений, суммарное и максимальное время (и гистограмму) | `Timer.Sample.start/stop` вокруг операции | `library.openlibrary.requests{outcome}` — `service/OpenLibraryClient.findByIsbn` |

Из Counter строят скорости (`rate(library_loans_issued_total[5m])` в Prometheus), из Gauge — график
уровня, из Timer — среднее (`sum/count`), максимум и процентили (гистограмма
`http_server_requests_seconds_bucket` → p95 на панели Grafana).

Особенность проекта: выдача засчитывается в Counter только **после фиксации транзакции**
(`TransactionSynchronization.afterCommit`) — пакетная выдача, откатившаяся на третьей книге, не
увеличит счётчик на две (тест `LoanMetricsTest.rolledBackTransaction_isNotCounted`).

## 9. Для чего каждому запросу присваивается идентификатор? Как он помогает при поиске ошибок?

Под нагрузкой строки журнала разных запросов перемешиваются: десятки потоков пишут одновременно.
Идентификатор связывает все строки одного запроса и ответ, который получил клиент.

В проекте `web/RequestIdFilter`:

1. берёт `X-Request-Id` клиента (только безопасный: `[A-Za-z0-9._:-]{1,64}`, иначе новый UUID —
   чтобы нельзя было подделать строки журнала переводом строки);
2. кладёт его в MDC (`requestId`) — он попадает в каждую строку журнала этого запроса (в dev —
   `[requestId]` в шаблоне, в prod — поле `requestId` JSON);
3. возвращает в заголовке ответа `X-Request-Id` и в свойстве `requestId` каждого ProblemDetail;
4. пишет итоговую строку: `POST /api/loans 409 12 ms requestId=… user=librarian1`.

Сценарий: пользователь сообщает «при выдаче пришла ошибка», прикладывая ответ
`{"status":500, "requestId":"3f1c…"}`. Поиск `requestId` в журнале (`docker compose logs app |
grep 3f1c…`) сразу даёт строку запроса, SQL-ошибку и трассировку стека именно этого запроса.
Если клиент сам передаёт `X-Request-Id` (шлюз, другой сервис), запрос прослеживается через несколько
систем.

## 10. Что происходит при корректной остановке приложения?

`server.shutdown=graceful` и `spring.lifecycle.timeout-per-shutdown-phase=20s`
(`application.properties`). По сигналу SIGTERM (`docker compose stop app`):

1. readiness переходит в `REFUSING_TRAFFIC`, Tomcat перестаёт принимать **новые** подключения;
2. начатые запросы продолжают выполняться — до 20 с;
3. затем по фазам закрывается контекст: брокер STOMP, пулы задач (виртуальные потоки ЛР 7
   дожидаются задач), `EntityManagerFactory`, пул соединений HikariCP;
4. процесс завершается с кодом 0. Если запросы не уложились в 20 с, они прерываются.

Docker ждёт `stop_grace_period: 30s` (`compose.yaml`) — больше 20 с приложения, иначе через 10 с по
умолчанию пришёл бы SIGKILL и прервал запросы.

Проверка в проекте: долгий пакетный запрос ЛР 7 (`POST /api/books/details/batch`, Open Library
недоступен — 5 с ожидания) и через 1 с `docker compose stop app`. Журнал:

```
10:05:08.597 GracefulShutdown  Commencing graceful shutdown. Waiting for active requests to complete
10:05:12.640 access            POST /api/books/details/batch 200 5093 ms requestId=graceful-check user=-
10:05:12.666 GracefulShutdown  Graceful shutdown complete
```

Клиент получил `HTTP 200 за 5.1 с` — запрос, начатый до остановки, завершился успешно.
