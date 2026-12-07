# LAB9_COMPLETE_GUIDE — ЛР 9: контейнеризация и эксплуатация «Библиотеки»

Полное руководство по лабораторной работе № 9: что сделано, где лежит, как работает «под капотом»,
как проверить. Документ рассчитан на защиту без открытия кода. Реальные ответы API — в
[`API_EXAMPLES.md`](API_EXAMPLES.md), ответы на контрольные вопросы — в
[`LAB9_ANSWERS.md`](LAB9_ANSWERS.md), передача ЛР 10 — [`LAB10_AGENT_HANDOFF.md`](LAB10_AGENT_HANDOFF.md).

Все числа и журналы в этом документе сняты 2026-12-07 на этом компьютере (Linux, Docker Compose
v5.6.1, JDK 21.0.12 Microsoft Build).

---

## Содержание

1. [Общая информация](#1-общая-информация)
2. [Архитектура и ключевые решения](#2-архитектура-и-ключевые-решения)
3. [Задание 1. Образ Docker](#3-задание-1-образ-docker)
4. [Задание 2. Запуск через Docker Compose](#4-задание-2-запуск-через-docker-compose)
5. [Задание 3. Профили](#5-задание-3-профили)
6. [Задание 4. Типизированная конфигурация AppProperties](#6-задание-4-типизированная-конфигурация-appproperties)
7. [Задание 5. Мониторинг (Actuator)](#7-задание-5-мониторинг-actuator)
8. [Задание 6. Метрики](#8-задание-6-метрики)
9. [Задание 7. Журналирование](#9-задание-7-журналирование)
10. [Задание 8. Корректная остановка](#10-задание-8-корректная-остановка)
11. [Дополнительное задание. Prometheus и Grafana](#11-дополнительное-задание-prometheus-и-grafana)
12. [Ревью /critique и исправления](#12-ревью-critique-и-исправления)
13. [Миграции БД](#13-миграции-бд)
14. [Конфигурация: все параметры и переменные окружения](#14-конфигурация-все-параметры-и-переменные-окружения)
15. [Тесты](#15-тесты)
16. [Запуск с нуля](#16-запуск-с-нуля)
17. [Известные ограничения, проблемы и долги](#17-известные-ограничения-проблемы-и-долги)

---

## 1. Общая информация

**Тема:** контейнеризация и эксплуатация Spring Boot приложений.

**Цель (методичка):** научиться собирать образ Docker для Java-приложения; запускать
многокомпонентное приложение через Docker Compose; разделять конфигурацию по профилям и передавать
секреты через переменные окружения; освоить Spring Boot Actuator и Micrometer; настроить журналирование
для эксплуатации.

**Основа:** проект ЛР 8 (`Atambek07/JAVA_LAB_8`): REST API с JWT, веб-интерфейс Thymeleaf + HTMX,
WebSocket, Open Library, обложки, отчёты. Репозиторий ЛР 9 — `Atambek07/JAVA_LAB_9`.

### 1.1. Что реализовано

| Задание | Что сделано | Коммит |
|---|---|---|
| 1. Образ Docker | Maven Wrapper; многоэтапный `Dockerfile` (21-jdk → 21-jre-alpine), слои Spring Boot, пользователь `spring` (uid 10001), `.dockerignore`; образ 289 МБ; пересборка после правки класса 12,6 с против 211 с | `2e23884` |
| 2. Compose | сервис `app` из Dockerfile, `depends_on: service_healthy`, `pg_isready`, `env_file: .env`, том `library-storage`; `.env.example`; данные переживают `down`/`up` | `a957f8d` |
| 3. Профили | `application-dev.properties`, `application-prod.properties`; `SPRING_PROFILES_ACTIVE`, в контейнере `prod`, по умолчанию `dev` | `c024792` |
| 4. AppProperties | запись `@ConfigurationProperties(prefix="app") @Validated` со всеми параметрами ЛР 6–8 и ограничениями; `@Value` больше нет; понятная ошибка старта | `6e4c11c`, `5068a65` |
| 5. Actuator | health/info/metrics; probes; `OpenLibraryHealthIndicator`; health — всем без деталей, остальное — ADMIN; build-info; healthcheck `app` в Compose | `4a92c44` |
| 6. Метрики | `library.loans.issued`, `.rejected`, `.active`, `library.openlibrary.requests` | `f3570e4` |
| 7. Журналирование | `RequestIdFilter`: `X-Request-Id` → MDC, заголовок, `requestId` в ProblemDetail; строка на запрос; ECS JSON в prod; секреты не пишутся | `a9ce6a2` |
| 8. Остановка | `server.shutdown=graceful`, 20 с; `stop_grace_period: 30s`; проверено долгим batch-запросом | `ec797fc` |
| Доп. задание | `micrometer-registry-prometheus`; Prometheus (15 с) и Grafana с панелью из 4 графиков | `f68f37c` |
| Ревью | 8 исправлений по `/critique` | `897de1a` |

### 1.2. Технологии и версии

| Компонент | Версия | Зачем |
|---|---|---|
| Java (Temurin в образе, Microsoft Build на хосте) | 21 | язык и среда выполнения |
| Spring Boot | 4.1.2 | основа приложения |
| Spring Framework / Spring MVC | 7.0.10 | веб-слой |
| Spring Security | 7.1.2 | JWT, формы, правила для Actuator |
| Hibernate ORM | 7.4.13.Final | JPA |
| Hibernate Validator | 9.1.5.Final | `@Validated` для `AppProperties` (`@DurationMin`, `@URL`) |
| Spring Boot Actuator | 4.1.2 | health, info, metrics, probes, prometheus |
| Micrometer (core, registry-prometheus) | 1.17.2 | `MeterRegistry`, формат Prometheus |
| Tomcat embed | 11.0.27 | сервер, graceful shutdown |
| PostgreSQL (образ) / драйвер | 17 / 42.7.14 | БД |
| Flyway | 11.10.1 | миграции (новых в ЛР 9 нет) |
| springdoc-openapi | 3.1.1 | Swagger (только dev) |
| Maven Wrapper / Maven | 3.3.4 / 3.9.11 | сборка в Docker без установленного Maven |
| Docker-образы | `eclipse-temurin:21-jdk`, `eclipse-temurin:21-jre-alpine`, `postgres:17`, `prom/prometheus:v3.5.0`, `grafana/grafana:12.1.1` | контейнеры |
| Testcontainers | 2.0.5 | PostgreSQL в тестах |
| JaCoCo | 0.8.12 | покрытие (порог 60 %) |

### 1.3. Новые зависимости `pom.xml`

| Зависимость | Зачем |
|---|---|
| `org.springframework.boot:spring-boot-starter-actuator` | задание 5: конечные точки Actuator, `MeterRegistry` (Micrometer core) |
| `io.micrometer:micrometer-registry-prometheus` | доп. задание: `/actuator/prometheus` в текстовом формате Prometheus |
| цель `build-info` у `spring-boot-maven-plugin` | задание 5: `META-INF/build-info.properties` → раздел `build` в `/actuator/info` |
| `DB_PASSWORD` в `environmentVariables` surefire | после ревью у `DB_PASSWORD` нет значения по умолчанию; тестам нужно любое значение (подключение идёт к Testcontainers) |

### 1.4. Изменения REST-контрактов (было → стало)

| Что | ЛР 8 | ЛР 9 |
|---|---|---|
| Заголовок ответа `X-Request-Id` | нет | у каждого ответа (свой или из запроса) |
| ProblemDetail | `type,title,status,detail,instance[,errors]` | + `requestId` |
| Swagger UI, `/v3/api-docs` | всегда | только профиль `dev` (в prod — 404) |
| `/actuator/**` | не было (попал бы в веб-цепочку → `/login`) | API-цепочка: health — всем, остальное — ADMIN; в prod — порт 9091 |
| Пути, тела, коды ответов API ЛР 3–8 | — | без изменений |

Пример ProblemDetail в ЛР 9 (реальный ответ):

```json
{"detail":"Книга с ISBN 9780000000002 не найдена в каталоге","instance":"/api/books/9780000000002","status":404,"title":"Not Found","requestId":"demo-lab9-001"}
```

### 1.5. Карта изменений

| Файл | Статус | Что и зачем |
|---|---|---|
| `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | новый | Maven Wrapper (Maven 3.9.11, тип `only-script`) — `./mvnw` в Dockerfile |
| `Dockerfile` | новый | задание 1: многоэтапная сборка, слои, непривилегированный пользователь |
| `.dockerignore` | новый | задание 1: без `target`, IDE, `.env`, `.git`, `docs`, `storage` |
| `compose.yaml` | изменён | задания 2, 5, 8, доп.: сервисы `app`, `prometheus`, `grafana`; healthcheck; тома; `name: library-lab9`; порты на 127.0.0.1 |
| `.env.example` | новый | задание 2: все переменные с описанием |
| `monitoring/prometheus.yml` | новый | доп.: опрос `app:9091/actuator/prometheus` раз в 15 с |
| `monitoring/grafana/provisioning/datasources/prometheus.yml` | новый | доп.: источник данных Grafana |
| `monitoring/grafana/provisioning/dashboards/library.yml` | новый | доп.: загрузка панелей из файла |
| `monitoring/grafana/dashboards/library.json` | новый | доп.: панель «Библиотека — ЛР 9» (4 графика) |
| `pom.xml` | изменён | actuator, prometheus, build-info, `DB_PASSWORD` для тестов, описание |
| `src/main/resources/application.properties` | изменён | профиль по умолчанию, Actuator, graceful, correlation, гистограмма, Hikari 3 с, секреты без значений по умолчанию |
| `src/main/resources/application-dev.properties` | новый | задание 3 |
| `src/main/resources/application-prod.properties` | новый | задания 3, 5, 7, доп. |
| `config/AppProperties.java` | новый | задание 4 |
| `config/SecurityConfig.java` | изменён | `@EnableConfigurationProperties`, `/actuator/**` в API-цепочке, правило prometheus на порту управления, фильтр `rememberUser()` в обеих цепочках, ключ JWT из `AppProperties` |
| `config/OpenLibraryConfig.java` | изменён | `RestClient` и кэш из `AppProperties` |
| `service/JwtService`, `AuthService`, `AdminInitializer`, `BookDetailsService`, `CoverService`, `OverdueReportService` | изменены | `AppProperties` вместо `@Value`; `BookDetailsService` переносит MDC в виртуальные потоки |
| `service/OpenLibraryHealthIndicator.java` | новый | задание 5: UP/DOWN + время ответа, кэш 30 с |
| `service/LoanMetrics.java` | новый | задание 6: счётчики и Gauge выдач |
| `service/OpenLibraryClient.java` | изменён | задание 6: Timer `library.openlibrary.requests` |
| `LibraryService.java` | изменён | задание 6: вызовы `LoanMetrics` при выдаче и отказах |
| `repository/LoanRepository.java` | изменён | `countByReturnedOnIsNull()` для Gauge |
| `web/RequestIdFilter.java` | новый | задание 7 |
| `web/ApiExceptionHandler.java` | изменён | `requestId` во всех ProblemDetail; `/actuator` — путь API (ProblemDetail, не HTML) |
| `src/test/...` | новые и изменённые | см. главу 15 |
| `docs/lab9/*.md`, `README.md` | новые / переписан | документация |

---

## 2. Архитектура и ключевые решения

### 2.1. Компоненты в Docker

```mermaid
flowchart LR
    user[Браузер / curl] -->|8080 → APP_PORT| app
    subgraph compose["Compose-проект library-lab9 (сеть default)"]
        app["app\nlibrary-app:latest\nprod, uid 10001\n:8080 приложение\n:9091 Actuator"]
        db[("db\npostgres:17\n:5432")]
        prom["prometheus\nv3.5.0\n:9090"]
        graf["grafana\n12.1.1\n:3000"]
        app -->|JDBC db:5432| db
        prom -->|каждые 15 с\nGET app:9091/actuator/prometheus| app
        graf -->|PromQL| prom
    end
    admin[Администратор] -->|127.0.0.1:9090| prom
    admin -->|127.0.0.1:3000| graf
    app -.->|HTTPS| ol[(openlibrary.org)]
    vol1[(library-db-data)] --- db
    vol2[(library-storage)] --- app
```

- Наружу (на все интерфейсы) опубликован только порт приложения. БД, Prometheus и Grafana — только на
  `127.0.0.1` хоста; порт управления 9091 не публикуется совсем.
- Порядок старта: `db` (healthy по `pg_isready`) → `app` (healthy по readiness) → `prometheus` → `grafana`.

### 2.2. Путь HTTP-запроса в ЛР 9

```
Tomcat :8080
 └─ RequestIdFilter (HIGHEST_PRECEDENCE): X-Request-Id → MDC requestId, заголовок ответа, таймер
     └─ springSecurityFilterChain
         ├─ API-цепочка @Order(1): /api/**, /v3/api-docs/**, /swagger-ui/**, /actuator/**
         │    JWT (Bearer) → rememberUser() запоминает имя → AuthorizationFilter
         └─ веб-цепочка @Order(2): всё остальное (formLogin, сессия, CSRF) → rememberUser()
             └─ DispatcherServlet → контроллер → @Valid → сервис (@PreAuthorize, @Transactional)
                 → LoanMetrics / OpenLibraryClient (Timer) → репозиторий → PostgreSQL
             ошибки → ApiExceptionHandler → ProblemDetail + requestId (API) или HTML (страницы)
 └─ (выход из RequestIdFilter) строка журнала «метод путь код мс requestId user», MDC очищается

Tomcat :9091 (только prod) — дочерний контекст Actuator
 └─ springSecurityFilterChain (тот же бин) → /actuator/health (всем), /actuator/prometheus
    (всем только на этом сервере), остальное — ADMIN
```

### 2.3. Решения и альтернативы

| Решение | Почему | Альтернативы и почему отвергнуты |
|---|---|---|
| Итоговый образ на `eclipse-temurin:21-jre-alpine` (**отклонение от методички, согласовано с пользователем**) | `eclipse-temurin:21-jre` (Ubuntu 26.04) сам весит 320 МБ — образ вышел 390 МБ, предел 300 МБ недостижим. На Alpine — 284 МБ, с Prometheus-реестром 289 МБ | оставить 390 МБ (нарушение предела); jlink-JRE (сложнее, дальше от методички) |
| `/actuator/**` в API-цепочке JWT (пользователь: «как в методичке») | единый способ входа ADMIN (Bearer), 401/403 в ProblemDetail | отдельная третья цепочка — больше кода при том же поведении |
| Actuator в prod на порту 9091, не опубликованном на хост (**решение пользователя**) | Prometheus опрашивает `/actuator/prometheus` каждые 15 с, а JWT живёт 15 мин — токен для сбора метрик неудобен. На закрытом порту prometheus открыт без токена | открыть prometheus всем на основном порту (метрики видны из сети) |
| Правило prometheus — по `ServletContext` запроса, а не по номеру порта | у дочернего контекста Actuator свой Tomcat и свой `ServletContext`; так правило работает и при случайных портах в тестах | сравнение `request.getLocalPort()` с `management.server.port` (в тестах порт `0` → случайный, не совпадает) |
| readiness = `readinessState` + `db` | без БД приложение бесполезно; Open Library — внешний сервис, его отказ не должен снимать приложение с балансировки | readiness по умолчанию (без БД); включить Open Library (по методичке нельзя) |
| Выдача засчитывается в Counter после `commit` | пакетная выдача атомарна: откат не должен оставлять «лишние» выдачи в метрике | счётчик сразу (завышает), событие `LoanEvent` (контракт `/topic/loans` пришлось бы менять ради категории) |
| `RequestIdFilter` первым, имя пользователя через `rememberUser()` внутри цепочек | requestId нужен и в отказах 401/403 Spring Security; к концу внешнего фильтра `SecurityContext` уже очищен | фильтр после Spring Security (401/403 без requestId) |
| Профиль по умолчанию `dev` (`spring.profiles.default`) | `mvn spring-boot:run` и тесты работают как в ЛР 8 (SQL, Swagger) | без профиля по умолчанию — третий, «никакой» набор настроек |
| `${JWT_SECRET:}` (пустое значение по умолчанию) + `@NotBlank` | Spring Boot печатает «Property: app.jwt.secret … задайте переменную окружения JWT_SECRET» вместо исключения о плейсхолдере | `${JWT_SECRET}` без значения — тоже называет переменную, но текстом исключения, без имени параметра |
| Плейсхолдеры в `@Scheduled(cron = "${...}")`, `@Retryable(delayString = "${...}")` оставлены | атрибуты аннотаций — константы времени компиляции, бин туда не передать; значения при этом **проверяются** в `AppProperties` (cron — `@AssertTrue` с `CronExpression.isValidExpression`, `retryDelay` — `@DurationMin/Max`) | SpEL с именем бина `app-kg.course.library.config.AppProperties` — нечитаемо |
| `name: library-lab9` в Compose (после ревью) | тома ЛР 4–8 назывались `library_*` (имя папки `library`): общая БД разных лаб, «пустая БД» без `down -v` невозможна | без имени — общие тома |

---

## 3. Задание 1. Образ Docker

**Требование.** `Dockerfile` в корне проекта с многоэтапной сборкой: сборка на
`eclipse-temurin:21-jdk` через `./mvnw package -DskipTests`, итог на `eclipse-temurin:21-jre` только с
приложением; слои Spring Boot (`extract --layers --launcher`), зависимости раньше кода;
непривилегированный пользователь; `.dockerignore` (target, IDE, `.env`); образ ≤ 300 МБ; сравнить
время первой и повторной сборки после изменения одного класса.

**Файлы:** `Dockerfile`, `.dockerignore`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`.

### 3.1. Maven Wrapper

В проекте не было `mvnw` (ловушка из AGENT.md, п. 9). Создан командой
`mvn wrapper:wrapper -Dtype=only-script`, версия Maven в `.mvn/wrapper/maven-wrapper.properties`:

```properties
wrapperVersion=3.3.4
distributionType=only-script
distributionUrl=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.11/apache-maven-3.9.11-bin.zip
```

`only-script` — без `maven-wrapper.jar` в репозитории: скрипт сам скачивает Maven 3.9.11 в
`~/.m2/wrapper` при первом запуске. Все тесты ЛР 9 гонялись через `./mvnw` — проверка, что wrapper
рабочий.

### 3.2. Dockerfile построчно

```dockerfile
# syntax=docker/dockerfile:1
```
Включает синтаксис BuildKit (нужен для `RUN --mount=type=cache`).

```dockerfile
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
```
- `AS build` — имя этапа, на него ссылается `COPY --from=build`.
- Сначала копируется **только** описание сборки. Слой `dependency:go-offline` (скачивание всех
  зависимостей) пересоздаётся, лишь когда меняются `pom.xml` или wrapper.
- `--mount=type=cache,target=/root/.m2` — кэш BuildKit для локального репозитория Maven: он не входит
  в слой образа, но сохраняется между сборками, поэтому даже после правки `pom.xml` качаются только
  новые артефакты.
- `chmod +x` — на случай, если бит исполнения потерян (Windows-клонирование).

```dockerfile
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
    && cp target/library-*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted
```
- Исходники копируются после зависимостей: правка класса инвалидирует только этот шаг.
- `-DskipTests` — тесты гоняются на хосте (`./mvnw verify`, им нужен Docker для Testcontainers).
- `library-*.jar` совпадает только с `library-1.0-SNAPSHOT.jar` (файл `.jar.original` не подходит под
  шаблон).
- `-Djarmode=tools … extract --layers --launcher` (Spring Boot 4) раскладывает jar по слоям из
  `BOOT-INF/layers.idx`: `dependencies/`, `spring-boot-loader/`, `snapshot-dependencies/`,
  `application/`; `--launcher` оставляет классы `JarLauncher`, чтобы запускать распакованное приложение.

```dockerfile
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S -g 10001 spring \
    && adduser -S -D -H -u 10001 -G spring -s /sbin/nologin spring \
    && mkdir -p /app/storage && chown spring:spring /app/storage
```
- Итоговый этап — только JRE. Alpine вместо Ubuntu — см. 2.3 (отклонение согласовано).
- `addgroup/adduser` BusyBox: `-S` системный, `-D` без пароля, `-H` без домашнего каталога, оболочка
  `/sbin/nologin`. UID 10001 — вне диапазона пользователей хоста.
- `/app/storage` создаётся заранее и отдаётся `spring`: Docker при первом монтировании пустого
  именованного тома копирует в него владельца и права этого каталога, поэтому приложение может писать
  обложки и отчёты.

```dockerfile
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./
```
Четыре слоя от самого стабильного к самому изменчивому. Реальные размеры (`docker history`):
`dependencies` 68,9 МБ, `spring-boot-loader` 0,4 МБ, `snapshot-dependencies` 0 Б (SNAPSHOT-зависимостей
нет), `application` 0,5 МБ. Файлы принадлежат `root` — пользователь `spring` их только читает.

```dockerfile
USER spring:spring
ENV SPRING_PROFILES_ACTIVE=prod \
    APP_STORAGE_DIR=/app/storage
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
```
- `USER` — дальше всё, включая `ENTRYPOINT`, выполняется от `spring`.
- `ENV` — профиль prod и каталог хранения по умолчанию (Compose задаёт их ещё раз явно).
- `EXPOSE 8080` — документация порта (публикует его Compose).
- exec-форма `ENTRYPOINT` (JSON-массив): `java` — процесс PID 1 и сам получает SIGTERM от
  `docker stop` (в shell-форме сигнал получил бы `sh`, а не JVM, и корректной остановки не было бы).
- `-XX:MaxRAMPercentage=75` — куча до 75 % лимита памяти контейнера (JVM 21 видит cgroup-лимиты).
  Флаг в `ENTRYPOINT`, а не в `JAVA_TOOL_OPTIONS`: иначе JVM печатает «Picked up JAVA_TOOL_OPTIONS…»
  мимо JSON-журнала (замечание ревью).

### 3.3. `.dockerignore`

```
target/  .idea/  *.iml  .vscode/  .env  .git/  storage/  docs/  monitoring/  *.log  .~lock.*
```

`target/` — сборка идёт заново внутри образа; `.env` — секреты не должны попасть в контекст сборки и
слои; `.git`, `docs`, `monitoring`, `storage` — не нужны для сборки и только раздувают контекст.

### 3.4. Размер и время сборки (реальные замеры)

| Замер | Значение |
|---|---|
| `eclipse-temurin:21-jre` (Ubuntu 26.04), только база | 320 МБ |
| Образ на `21-jre` (первая попытка) | 390 МБ — **больше предела** |
| `eclipse-temurin:21-jre-alpine`, база | 214 МБ |
| Образ на Alpine (задание 1) | 284 МБ |
| Образ на Alpine с `micrometer-registry-prometheus` (итог ЛР 9) | **289 МБ** |
| Первая сборка (пустой кэш, скачивание зависимостей) | **211 с** |
| Повторная сборка после изменения одного класса (`AppProperties`) | **12,6 с** (шаг `package` 10,5 с, остальное `CACHED`) |

Вывод повторной сборки (`docker compose build app`): шаги 4, 11–15, 18–20 — `CACHED`
(база, `COPY mvnw pom.xml`, `dependency:go-offline`, слои `dependencies`, `spring-boot-loader`),
выполнились только `COPY src` → `package` → `COPY application`.

Проверка пользователя:

```bash
docker run --rm --entrypoint id library-app:latest
# uid=10001(spring) gid=10001(spring) groups=10001(spring)
docker run --rm --entrypoint ls library-app:latest -la /app
# drwxr-xr-x root   root   BOOT-INF, META-INF, org
# drwxr-xr-x spring spring storage
```

---

## 4. Задание 2. Запуск через Docker Compose

**Требование.** Сервис приложения в `compose.yaml`: сборка из Dockerfile; запуск после готовности БД
(`depends_on` + `service_healthy`); healthcheck БД `pg_isready`; env из `.env`; каталог хранения ЛР 7 в
именованном томе. `.env.example` со всеми переменными и описанием; `.env` не в проекте. `docker compose
up --build` на машине без Java; данные переживают перезапуск.

**Файлы:** `compose.yaml`, `.env.example`, `.gitignore` (там `.env` с ЛР 6).

### 4.1. `compose.yaml` — ключевые места

```yaml
name: library-lab9
```
Имя проекта Compose. Без него имя берётся из папки (`library`), одинаковой во всех лабах — тома ЛР 4–8
(`library_library-db-data`) оказались бы общими. С ним тома `library-lab9_*` свои (исправление после
ревью, глава 12).

```yaml
  db:
    image: postgres:17
    environment:
      POSTGRES_PASSWORD: ${DB_PASSWORD:?DB_PASSWORD не задан в .env}
    ports:
      - "127.0.0.1:${DB_PORT:-6767}:5432"
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${POSTGRES_USER:-library} -d ${POSTGRES_DB:-library}"]
      interval: 5s
      timeout: 5s
      retries: 12
```
- `${VAR:?текст}` — без переменной Compose не стартует и печатает текст. Значения по умолчанию
  `secret` больше нет.
- Порт БД на хосте нужен только для запуска приложения вне Docker (`mvn spring-boot:run`) и слушает
  только `127.0.0.1`.
- `pg_isready` — утилита из образа postgres: код 0, когда сервер принимает подключения.
  `CMD-SHELL` — нужна подстановка переменных, поэтому команда идёт через `sh -c`.

```yaml
  app:
    build: .
    image: library-app:latest
    env_file:
      - path: .env
        required: true
    environment:
      SPRING_PROFILES_ACTIVE: prod
      SPRING_DATASOURCE_URL: jdbc:postgresql://db:5432/${POSTGRES_DB:-library}
      SPRING_DATASOURCE_USERNAME: ${POSTGRES_USER:-library}
      APP_STORAGE_DIR: /app/storage
    ports:
      - "${APP_PORT:-8080}:8080"
    volumes:
      - library-storage:/app/storage
    depends_on:
      db:
        condition: service_healthy
```
- `build: .` + `image:` — Compose собирает Dockerfile и помечает образ `library-app:latest`.
- `env_file` — все переменные `.env` (секреты `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_*`, расписания)
  попадают в окружение контейнера; `required: true` — без файла понятная ошибка.
- `environment` важнее `env_file`: профиль и адрес БД зафиксированы для контейнера. `db:5432` —
  имя сервиса в сети Compose и порт контейнера, а не хоста. Relaxed binding: `SPRING_DATASOURCE_URL`
  → `spring.datasource.url` (перекрывает `localhost:${DB_PORT}` из `application.properties`).
- `library-storage:/app/storage` — именованный том. Он живёт отдельно от контейнера: `docker compose
  down` удаляет контейнеры и сеть, но не тома (тома удаляет только `down -v`).
- `depends_on.db.condition: service_healthy` — `app` создаётся только после healthy БД (вопрос 4 в
  `LAB9_ANSWERS.md`).

### 4.2. `.env.example`

Перечислены все переменные: `DB_PASSWORD` (обязательна), `DB_PORT`, `POSTGRES_DB`, `POSTGRES_USER`,
`JWT_SECRET` (обязательна, ≥ 32 символов, команда генерации `openssl rand -base64 48`),
`ADMIN_USERNAME`, `ADMIN_PASSWORD` (обязательны), `APP_PORT`, `APP_STORAGE_DIR`, `APP_OVERDUE_CRON`,
`APP_DUE_SOON_CRON`, `APP_OPENLIBRARY_BASE_URL`, `APP_OPENLIBRARY_RETRY_DELAY`, `PROMETHEUS_PORT`,
`GRAFANA_PORT`, `GRAFANA_ADMIN_USER`, `GRAFANA_ADMIN_PASSWORD` (обязательна). Значения секретов пустые.
Таблица — в главе 14.

### 4.3. Проверка (реальный прогон, 2026-12-07)

```bash
cp .env.example .env        # заполнить DB_PASSWORD, JWT_SECRET, ADMIN_PASSWORD, GRAFANA_ADMIN_PASSWORD
docker compose up --build -d
docker compose ps
```

```
library-lab9-app-1        | Up 16 seconds (healthy)  | 0.0.0.0:8089->8080/tcp
library-lab9-db-1         | Up 22 seconds (healthy)  | 127.0.0.1:6790->5432/tcp
library-lab9-grafana-1    | Up                       | 127.0.0.1:3005->3000/tcp
library-lab9-prometheus-1 | Up                       | 127.0.0.1:9095->9090/tcp
```

(Порты 8089/6790/9095/3005 заданы в локальном `.env` проверки; по умолчанию 8080/6767/9090/3000.)
Тома: `library-lab9_library-db-data`, `library-lab9_library-storage`, `library-lab9_prometheus-data`,
`library-lab9_grafana-data`. На хосте сборка не использует Java/Maven: сборка идёт внутри образа
`eclipse-temurin:21-jdk`.

**Сохранность данных** (отдельный прогон, проект `lab9check`): загружена обложка
(`PUT /api/books/9785446109149/cover` → 204), зарегистрирован пользователь `persist1` (201), затем
`docker compose down` и `docker compose up -d`:

```
after restart: cover GET 200 image/png
login persist1 200
```

Обложка (том `library-storage`) и пользователь (том `library-db-data`) пережили пересоздание контейнеров.

---

## 5. Задание 3. Профили

**Требование.** `application-dev.properties` и `application-prod.properties`, выбор через
`SPRING_PROFILES_ACTIVE`. dev: вывод SQL, подробный журнал `kg.course.library`, Swagger UI включён.
prod: без SQL, INFO, Swagger UI и описание API выключены. В контейнере — prod.

**Файлы:** `src/main/resources/application.properties`, `application-dev.properties`,
`application-prod.properties`, тест `config/ProfilesIntegrationTest`.

```properties
# application.properties
spring.profiles.default=dev
```
Профиль по умолчанию — когда `SPRING_PROFILES_ACTIVE` не задан (тесты, `mvn spring-boot:run`).
Вывод SQL (доп. задание ЛР 4) перенесён из общего файла в dev.

```properties
# application-dev.properties
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.format_sql=true
logging.level.org.hibernate.SQL=debug
logging.level.kg.course.library=debug
springdoc.api-docs.enabled=true
springdoc.swagger-ui.enabled=true
spring.thymeleaf.cache=false
```
- `show-sql` + `format_sql` — Hibernate печатает каждый SQL с отступами; `org.hibernate.SQL=debug` —
  то же через журнал.
- Значения параметров SQL (`org.hibernate.orm.jdbc.bind=trace`) **сознательно не включены**: среди них
  хеши паролей и refresh-токенов (задание 7). Старая строка ЛР 4
  `logging.level.org.hibernate.type.descriptor.sql` в Hibernate 7 ничего не делала — удалена.
- `spring.thymeleaf.cache=false` — шаблоны перечитываются без перезапуска.

```properties
# application-prod.properties
spring.jpa.show-sql=false
logging.level.root=info
logging.level.kg.course.library=info
logging.level.org.hibernate.SQL=info
springdoc.api-docs.enabled=false
springdoc.swagger-ui.enabled=false
management.server.port=9091
logging.structured.format.console=ecs
management.endpoints.web.exposure.include=health,info,metrics,prometheus
```

В контейнере prod задаётся дважды: `ENV SPRING_PROFILES_ACTIVE=prod` в Dockerfile и
`environment.SPRING_PROFILES_ACTIVE: prod` в Compose. Первая строка журнала контейнера:
`The following 1 profile is active: "prod"`.

**Под капотом.** При старте Spring Boot читает `application.properties`, затем
`application-{профиль}.properties`; одинаковые ключи из файла профиля перекрывают общие. Выключенный
springdoc не регистрирует контроллеры `/v3/api-docs` и `/swagger-ui/**`; правило `permitAll` в API-цепочке
остаётся, поэтому запрос доходит до MVC и получает 404 (ProblemDetail для `/v3/api-docs`, HTML для
`/swagger-ui/index.html`).

**Проверка — тест `ProfilesIntegrationTest`** (два вложенных класса, каждый поднимает свой контекст на
PostgreSQL в Testcontainers):

- `DefaultIsDev`: активных профилей нет, профиль по умолчанию `dev`, `show-sql=true`,
  `logging.level.kg.course.library=debug`, `/v3/api-docs` и `/swagger-ui/index.html` — 200;
  `server.shutdown=graceful`, тайм-аут 20 с.
- `Prod`: профиль `prod`, `show-sql=false`, `info`, `logging.structured.format.console=ecs`,
  `/v3/api-docs` и `/swagger-ui/index.html` — 404.

---

## 6. Задание 4. Типизированная конфигурация AppProperties

**Требование.** Запись `AppProperties` с `@ConfigurationProperties(prefix = "app")` и `@Validated`:
секрет JWT, время жизни токена, адрес внешнего сервиса, каталог хранения, расписание отчёта (всё из ЛР
6–8). Ограничения на каждый параметр; секрет — `@NotBlank` и ≥ 32 символов. Компоненты получают
параметры через `AppProperties` вместо `@Value`. Без обязательной переменной приложение не стартует и
пишет понятное сообщение с именем параметра.

**Файлы:** `config/AppProperties.java`, `config/SecurityConfig.java` (`@EnableConfigurationProperties`),
все бывшие места `@Value`; тесты `config/AppPropertiesTest`, `config/TestAppProperties`.

### 6.1. Запись

```java
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Admin admin,
        @Valid @NotNull OpenLibrary openlibrary,
        @Valid @NotNull Storage storage,
        @Valid @NotNull Reports reports,
        @Valid @NotNull Notifications notifications) {
```
- `@ConfigurationProperties(prefix = "app")` — Spring Boot связывает все ключи `app.*` с компонентами
  записи через конструктор (constructor binding для record — по умолчанию). Кебаб-регистр
  (`access-ttl`) → camelCase (`accessTtl`).
- `@Validated` — после связывания Hibernate Validator проверяет ограничения; нарушение → исключение
  `BindValidationException` и отказ старта.
- `@Valid` на вложенных записях — каскадная проверка их полей; `@NotNull` — раздел должен быть.

| Вложенная запись | Параметры и ограничения | Откуда (ЛР) | Env |
|---|---|---|---|
| `Jwt` | `secret` `@NotBlank` + `@AssertTrue isSecretLongEnough()` (≥ 32 символов); `accessTtl` 1 мин…24 ч; `refreshTtl` 1 мин…90 дней | ЛР 6 | `JWT_SECRET` |
| `Admin` | `username`, `password` `@NotBlank` | ЛР 6 | `ADMIN_USERNAME`, `ADMIN_PASSWORD` |
| `OpenLibrary` | `baseUrl` `@NotBlank @URL`; `connectTimeout` 100 мс…30 с; `readTimeout` 100 мс…60 с; `cacheTtl` 1 с…1 день; `batchTimeout` 100 мс…1 мин; `retryDelay` 1 мс…5 с | ЛР 7 | `APP_OPENLIBRARY_BASE_URL`, `APP_OPENLIBRARY_RETRY_DELAY` |
| `Storage` | `dir` `@NotNull Path` | ЛР 7 | `APP_STORAGE_DIR` |
| `Reports` | `overdueCron` `@NotBlank` + `@AssertTrue` (валидное cron Spring) | ЛР 7 | `APP_OVERDUE_CRON` |
| `Notifications` | `dueSoonCron` `@NotBlank` + `@AssertTrue` | ЛР 8 | `APP_DUE_SOON_CRON` |

Длительности — `java.time.Duration`, ограничения Hibernate Validator `@DurationMin`/`@DurationMax`;
Spring Boot сам разбирает `15m`, `7d`, `500ms`.

```java
@AssertTrue(message = "JWT_SECRET должен быть не короче 32 символов")
public boolean isSecretLongEnough() {
    return secret == null || secret.isBlank() || secret.length() >= 32;
}
```
Длина проверяется методом, а не `@Size` на поле: при ошибке Spring Boot печатает **отклонённое
значение**, и с `@Size` в журнал попал бы сам секрет. Метод возвращает `false` — в отчёте `Value: "false"`
(найдено при ручной проверке, коммит `5068a65`). Пустое значение отсекает `@NotBlank`, поэтому метод его
пропускает (чтобы не было двух сообщений).

`toString()` у `Jwt` и `Admin` переопределён: `secret=***`, `password=***` — запись можно безопасно
вывести в журнал (тест `bindsAllParameters` проверяет).

### 6.2. Регистрация и использование

```java
@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(AppProperties.class)
public class SecurityConfig {
```
Регистрация на `SecurityConfig`: срезы `@WebMvcTest` проекта импортируют `SecurityConfig` и вместе с ним
получают `AppProperties` (ключ JWT нужен цепочке безопасности).

| Класс | Было (`@Value`) | Стало |
|---|---|---|
| `SecurityConfig.jwtSecretKey` | `app.jwt.secret` | `properties.jwt().secret()` (+ прежняя проверка ≥ 32 **байт** UTF-8) |
| `JwtService` | `app.jwt.access-ttl` | `properties.jwt().accessTtl()` |
| `AuthService` | `app.jwt.refresh-ttl` | `properties.jwt().refreshTtl()` |
| `AdminInitializer` | `app.admin.*` + ручная проверка на пустоту | `properties.admin()` (пустоту ловит `@NotBlank`) |
| `OpenLibraryConfig.openLibraryRestClient` | base-url, connect/read timeout | `properties.openlibrary()` |
| `OpenLibraryConfig.cacheManager` | `app.openlibrary.cache-ttl` | `properties.openlibrary().cacheTtl()` |
| `BookDetailsService` | `app.openlibrary.batch-timeout` | `properties.openlibrary().batchTimeout()` |
| `CoverService`, `OverdueReportService` | `app.storage.dir` | `properties.storage().dir()` |

`grep -rn "@Value" src/main/java` — пусто. Остались плейсхолдеры в атрибутах аннотаций
`@Scheduled(cron = "${app.reports.overdue-cron}")`, `@Scheduled(cron = "${app.notifications.due-soon-cron}")`,
`@Retryable(delayString = "${app.openlibrary.retry-delay}")` — это не `@Value`, значение туда нельзя
передать из бина; сами значения проверяются в `AppProperties` до запуска планировщика.

В `application.properties` секреты получили пустое значение по умолчанию —
`app.jwt.secret=${JWT_SECRET:}`, `app.admin.username=${ADMIN_USERNAME:}`,
`app.admin.password=${ADMIN_PASSWORD:}` — чтобы отсутствие переменной дошло до валидации и дало
понятное сообщение.

### 6.3. Сообщение при отсутствии переменных (реальный вывод)

```bash
docker compose run --rm --no-deps -e JWT_SECRET= -e ADMIN_PASSWORD= app
```

```
***************************
APPLICATION FAILED TO START
***************************

Description:

Binding to target kg.course.library.config.AppProperties failed:

    Property: app.jwt.secret
    Value: ""
    Reason: задайте переменную окружения JWT_SECRET

    Property: app.admin.password
    Value: ""
    Reason: задайте переменную окружения ADMIN_PASSWORD

Action:

Update your application's configuration
```

(Вывод снят до коммита `5068a65`; тогда для пустого секрета печаталась ещё строка о длине — после
исправления длина для пустого значения не проверяется.) Слабый секрет:

```bash
docker compose run --rm --no-deps -e JWT_SECRET=weak-secret-123 app
```

```
    Property: app.jwt.secretLongEnough
    Value: "false"
    Reason: JWT_SECRET должен быть не короче 32 символов
```

`DB_PASSWORD` не входит в `app.*` (это `spring.datasource.password=${DB_PASSWORD}`): без него Compose
не стартует (`DB_PASSWORD не задан в .env`), а локальный запуск падает с
`Could not resolve placeholder 'DB_PASSWORD'`.

### 6.4. Тесты

`AppPropertiesTest` (6 тестов, `ApplicationContextRunner` — контекст только с записью свойств):
`bindsAllParameters` (все значения связаны, секреты не в `toString`), `missingJwtSecret_failsWithParameterAndVariableName`,
`shortJwtSecret_fails` (сообщение есть, значение секрета — нет), `blankAdminPassword_fails`,
`invalidCron_fails`, `invalidUrlAndTooShortTimeout_fail`. `TestAppProperties` — фабрика записи для
модульных тестов сервисов (`AdminInitializerTest`, `BookDetailsServiceTest`, `OverdueReportServiceTest`,
`OpenLibraryCacheTest`).

---

## 7. Задание 5. Мониторинг (Actuator)

**Требование.** `spring-boot-starter-actuator`; по HTTP только health, info, metrics. Пробы liveness и
readiness. `HealthIndicator` Open Library: UP/DOWN и время ответа, не влияет на readiness. info — версия
и время сборки (build-info). health — всем без деталей; детали и остальное — администратору. Healthcheck
сервиса приложения в Compose по `/actuator/health/readiness`.

**Файлы:** `pom.xml`, `application.properties`, `application-prod.properties`,
`config/SecurityConfig.java`, `web/ApiExceptionHandler.java`, `service/OpenLibraryHealthIndicator.java`,
`compose.yaml`; тесты `OperationsIntegrationTest`, `ManagementPortIntegrationTest`,
`OpenLibraryHealthIndicatorTest`, `SecurityMatrixTest`.

### 7.1. Настройки

```properties
management.endpoints.web.exposure.include=health,info,metrics
management.endpoint.health.probes.enabled=true
management.endpoint.health.show-details=when-authorized
management.endpoint.health.show-components=when-authorized
management.endpoint.health.roles=ADMIN
management.endpoint.health.group.readiness.include=readinessState,db
```
- `exposure.include` — какие конечные точки доступны по HTTP (остальные, например `env`, `beans`, —
  404 даже для ADMIN; строки матрицы `ADMIN GET /actuator/env → 404`).
- `probes.enabled` — группы `liveness` и `readiness` и пути `/actuator/health/liveness|readiness`.
- `show-details/show-components=when-authorized` + `roles=ADMIN` — подробности видит только
  пользователь с ролью ADMIN (`request.isUserInRole("ADMIN")` → полномочие `ROLE_ADMIN` из JWT).
- `group.readiness.include=readinessState,db` — готовность = состояние приложения + БД. Open Library
  в группу **не входит**.
- Версия и время сборки: цель `build-info` плагина создаёт `META-INF/build-info.properties`, Spring Boot
  отдаёт его в `/actuator/info` как `build`.

prod: `management.server.port=9091` — Actuator на отдельном Tomcat (решение пользователя, глава 2.3).

### 7.2. Безопасность

```java
.securityMatcher("/api/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/actuator/**")
...
.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
.requestMatchers(prometheusOnManagementServer).permitAll()
.requestMatchers("/actuator/**").hasRole(ADMIN)
```
- Без добавления в `securityMatcher` путь `/actuator/**` попадал в веб-цепочку и перенаправлял на
  `/login`. Теперь — JWT, без сессии, отказы через `AuthenticationEntryPoint`/`AccessDeniedHandler` ЛР 6.
- `ApiExceptionHandler.isApiPath` дополнен `/actuator`: отказ — ProblemDetail
  (`application/problem+json`), а не HTML-страница ошибки.
- Порт управления: Spring Boot регистрирует бин `springSecurityFilterChain` и в дочернем контексте
  Actuator — правила действуют на обоих портах (тест `securityRulesApplyOnManagementPort`: анонимный
  `/actuator/metrics` на порту управления → 401 ProblemDetail).

### 7.3. `OpenLibraryHealthIndicator`

```java
@Component
public class OpenLibraryHealthIndicator implements HealthIndicator {
    static final long CACHE_NANOS = 30_000_000_000L;
    ...
    public Health health() {
        Health last = cached;
        if (last != null && System.nanoTime() - cachedAt < CACHE_NANOS) {
            return last;
        }
        Health fresh = check();
        cachedAt = System.nanoTime();
        cached = fresh;
        return fresh;
    }

    private Health check() {
        long start = System.nanoTime();
        try {
            int status = restClient.head().uri("/").retrieve().toBodilessEntity().getStatusCode().value();
            return Health.up().withDetail("status", status).withDetail("responseTimeMs", elapsedMillis(start)).build();
        } catch (RestClientResponseException e) {
            Health.Builder builder = e.getStatusCode().is5xxServerError() ? Health.down() : Health.up();
            return builder.withDetail("status", e.getStatusCode().value())
                    .withDetail("responseTimeMs", elapsedMillis(start)).build();
        } catch (RestClientException e) {
            return Health.down()
                    .withDetail("error", e.getMostSpecificCause().getClass().getSimpleName())
                    .withDetail("responseTimeMs", elapsedMillis(start)).build();
        }
    }
```
- Имя составляющей `openLibrary` — имя бина `openLibraryHealthIndicator` без суффикса.
- Запрос `HEAD /` через тот же `RestClient` (`openLibraryRestClient`): базовый адрес и тайм-ауты из
  `AppProperties` (2 с соединение, 3 с чтение). Тело не скачивается.
- Ответил 2xx/3xx/4xx — сервис жив (UP); 5xx, тайм-аут, нет соединения/DNS — DOWN. В деталях — код,
  время ответа в мс, тип ошибки (текст исключения не раскрывается).
- Результат кэшируется на 30 с (после ревью): частые `/actuator/health` не превращаются в поток запросов
  к Open Library и не держат потоки Tomcat.
- Общий `/actuator/health` при DOWN Open Library → 503 `DOWN` (так задумано: внешняя зависимость
  неисправна). Readiness и liveness при этом 200 `UP` — тест `openLibraryDown_overallDown_butReadinessUp`.

### 7.4. Healthcheck приложения в Compose

```yaml
    healthcheck:
      test: ["CMD", "wget", "-q", "-O", "/dev/null", "http://localhost:9091/actuator/health/readiness"]
      interval: 10s
      timeout: 5s
      retries: 5
      start_period: 60s
```
В Alpine нет `curl`; BusyBox `wget` завершается с кодом 1 при ответе не 2xx. `start_period` — время на
старт JVM и миграции, неудачи в этот период не считаются. От healthy `app` зависит `prometheus`.

### 7.5. Реальные ответы (контейнер, prod)

```bash
docker compose exec -T app wget -q -O - http://localhost:9091/actuator/health
# {"groups":["liveness","readiness"],"status":"UP"}
docker compose exec -T app wget -q -O - http://localhost:9091/actuator/health/liveness
# {"status":"UP"}
```

С токеном ADMIN:

```json
{"components":{"db":{"details":{"database":"PostgreSQL","validationQuery":"isValid()"},"status":"UP"},
 "diskSpace":{"details":{"total":626887958528,"free":345909403648,"threshold":10485760,"path":"/app/.","exists":true},"status":"UP"},
 "livenessState":{"status":"UP"},
 "openLibrary":{"details":{"status":200,"responseTimeMs":263},"status":"UP"},
 "ping":{"status":"UP"},"readinessState":{"status":"UP"},
 "ssl":{"details":{"expiringChains":[],"invalidChains":[],"validChains":[]},"status":"UP"}},
 "groups":["liveness","readiness"],"status":"UP"}
```

Readiness с токеном ADMIN — только `db` и `readinessState`:

```json
{"components":{"db":{"details":{"database":"PostgreSQL","validationQuery":"isValid()"},"status":"UP"},"readinessState":{"status":"UP"}},"status":"UP"}
```

info: `{"build":{"artifact":"library","name":"library","time":"2026-12-07T10:26:03.654Z","version":"1.0-SNAPSHOT","group":"kg.course"}}`.
Основной порт: `GET :8089/actuator/health` → 404 (`No static resource actuator/health.`).
Все варианты (401/403/404) — `API_EXAMPLES.md`, раздел 16.

### 7.6. Тесты

- `OperationsIntegrationTest` (Actuator-часть, 7 тестов): статус без деталей для анонима и
  библиотекаря, все составляющие и `responseTimeMs` для ADMIN, Open Library DOWN → общий 503, readiness
  и liveness 200, readiness ADMIN — `db` и `readinessState` без `openLibrary`, info с
  `build.version=1.0-SNAPSHOT` и `build.time`, отказ — ProblemDetail, а не перенаправление. Индикатор
  Open Library заменён `@MockitoBean` (у заглушки подменяются оба метода `health()` и
  `health(boolean)` — Actuator вызывает второй).
- `ManagementPortIntegrationTest` (5 тестов, настоящий сервер на случайных портах,
  `management.server.port=0`): пробы на порту управления, правила безопасности там же, на основном порту
  Actuator нет.
- `OpenLibraryHealthIndicatorTest` (5 тестов, `MockRestServiceServer`): UP 200, 4xx → UP, 503 → DOWN,
  `ConnectException` → DOWN, кэш (второй вызов не делает запроса).
- `SecurityMatrixTest`: +12 строк матрицы для Actuator.

---

## 8. Задание 6. Метрики

**Требование.** Через `MeterRegistry`: `library.loans.issued` (Counter, тег категории),
`library.loans.rejected` (Counter, тег причины), `library.loans.active` (Gauge),
`library.openlibrary.requests` (Timer). Проверить `/actuator/metrics/{name}`.

**Файлы:** `service/LoanMetrics.java`, `LibraryService.java`, `repository/LoanRepository.java`,
`service/OpenLibraryClient.java`; тесты `LoanMetricsTest`, `LibraryServiceTest`, `OpenLibraryClientTest`,
`OperationsIntegrationTest.loanMetrics_visibleInActuator`.

### 8.1. `LoanMetrics`

```java
public LoanMetrics(MeterRegistry registry, LoanRepository loans) {
    this.registry = registry;
    for (ReaderCategory category : ReaderCategory.values()) {
        issuedCounter(category);
    }
    REJECT_REASONS.forEach(this::rejectedCounter);
    Gauge.builder(ACTIVE, loans, LoanRepository::countByReturnedOnIsNull)
            .description("Текущее количество активных выдач")
            .strongReference(true)
            .register(registry);
}
```
- `MeterRegistry` — бин Actuator (составной реестр: простой для `/actuator/metrics` и Prometheus).
- Счётчики всех категорий (`STUDENT`, `TEACHER`, `GUEST`) и причин (`overdue`, `limit`, `no_copies`)
  регистрируются сразу с нулём: метрика видна до первой выдачи, на графике нет «дыр».
- Gauge хранит ссылку на репозиторий и функцию; значение вычисляется **при каждом чтении** —
  `SELECT count(*) FROM loans WHERE returned_on IS NULL`. `strongReference(true)` — Micrometer по
  умолчанию держит объект слабой ссылкой.
- Повторный `Counter.builder(...).register(registry)` с тем же именем и тегами возвращает существующий
  счётчик — поэтому методы `issuedCounter/rejectedCounter` безопасно вызывать при каждой выдаче.

```java
public void issued(ReaderCategory category) {
    Counter counter = issuedCounter(category);
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                counter.increment();
            }
        });
    } else {
        counter.increment();
    }
}
```
Выдача засчитывается **после фиксации транзакции**: `issueBooksBatch` выдаёт несколько книг в одной
транзакции, и если третья нарушает правило, откатываются все — счётчик не должен вырасти на две.
Отказ (`rejected`) считается сразу: он и есть причина отката.

### 8.2. Где вызывается

`LibraryService.issueValidated` (общая точка обычной и пакетной выдачи, а значит и REST, и веб-страницы
`/loans`):

```java
if (loanRepository.existsByReaderCardNumberAndReturnedOnIsNullAndDueOnBefore(cardNumber, date)) {
    metrics.rejected("overdue");
    throw new OverdueException(...);
}
if (loanRepository.countByReaderCardNumberAndReturnedOnIsNull(cardNumber) >= reader.getCategory().maxBooks()) {
    metrics.rejected("limit");
    throw new LimitExceededException(...);
}
if (loanRepository.countByBookIsbnAndReturnedOnIsNull(book.getIsbn()) >= book.getCopies()) {
    metrics.rejected("no_copies");
    throw new BookUnavailableException(...);
}
...
Loan loan = loanRepository.save(new Loan(book, reader, date, dueOn, null));
metrics.issued(reader.getCategory());
```
«Читатель/книга не найдены» (404) — не отказ по правилам выдачи и в `rejected` не попадают.

### 8.3. Timer Open Library

```java
public Optional<BookDetails> findByIsbn(Isbn isbn) {
    log.info("Запрос к Open Library: ISBN {}", isbn.value());
    Timer.Sample sample = Timer.start(meterRegistry);
    String outcome = "error";
    try {
        Optional<BookDetails> result = fetch(isbn);
        outcome = result.isPresent() ? "success" : "not_found";
        return result;
    } catch (ExternalServiceTimeoutException e) {
        outcome = "timeout";
        throw e;
    } finally {
        sample.stop(Timer.builder(REQUESTS_TIMER).description("Время обращения к Open Library")
                .tag("outcome", outcome).register(meterRegistry));
    }
}
```
- Тег `outcome`: `success`, `not_found`, `timeout`, `error`.
- Метод под прокси `@Cacheable` и `@Retryable`: ответ из кэша **не** измеряется (метод не вызывается),
  каждая попытка повтора — отдельное измерение.

### 8.4. Реальные значения (контейнер, после сценария `API_EXAMPLES.md`)

```
GET /actuator/metrics/library.loans.issued
{"availableTags":[{"tag":"category","values":["GUEST","STUDENT","TEACHER"]}],"description":"Количество выданных книг","measurements":[{"statistic":"COUNT","value":6.0}],"name":"library.loans.issued"}
```

Prometheus-формат (`/actuator/prometheus`, строки `library_*`):

```
library_loans_active 5.0
library_loans_issued_total{category="GUEST"} 1.0
library_loans_issued_total{category="STUDENT"} 1.0
library_loans_issued_total{category="TEACHER"} 4.0
library_loans_rejected_total{reason="limit"} 1.0
library_loans_rejected_total{reason="no_copies"} 1.0
```

Остальные (`rejected`, `active`, `openlibrary.requests`, фильтр `?tag=category:TEACHER`) —
`API_EXAMPLES.md`, раздел 16.

### 8.5. Тесты

- `LoanMetricsTest` (6): нулевые счётчики заранее; вне транзакции — сразу; в транзакции — только после
  `afterCommit`; откат — не засчитан; отказы по причинам; Gauge читает репозиторий при каждом чтении.
- `LibraryServiceTest`: успешная выдача → `metrics.issued(STUDENT)`; просрочка/лимит/нет экземпляров →
  `rejected("overdue"|"limit"|"no_copies")`, `issued` не вызывается.
- `OpenLibraryClientTest.requestsAreTimed_withOutcomeTag`: success, not_found, timeout — по одному
  измерению, время > 0.
- `OperationsIntegrationTest.loanMetrics_visibleInActuator`: выдача TEACHER и отказ GUEST по лимиту
  через REST → значения в `/actuator/metrics/...`, Gauge равен `count(*)` в БД.

---

## 9. Задание 7. Журналирование

**Требование.** `OncePerRequestFilter`: `X-Request-Id` или новый UUID → MDC, заголовок ответа, свойство
`requestId` во всех ProblemDetail. В prod — JSON (`logging.structured.format.console=ecs`). Одна строка
на запрос: метод, путь, код, длительность, идентификатор, пользователь. Не писать пароли, токены и
`Authorization`.

**Файлы:** `web/RequestIdFilter.java`, `config/SecurityConfig.java`, `web/ApiExceptionHandler.java`,
`service/BookDetailsService.java`, `application.properties`, `application-prod.properties`,
`application-dev.properties`; тесты `OperationsIntegrationTest` (6 тестов задания 7),
`BookDetailsServiceTest.batch_propagatesRequestIdToWorkerThreads`, `AuthIntegrationTest`.

### 9.1. Фильтр

```java
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._:-]{1,64}");

    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) ... {
        String requestId = request.getHeader(HEADER);
        if (requestId == null || !SAFE_ID.matcher(requestId).matches()) {
            requestId = UUID.randomUUID().toString();
        }
        long start = System.nanoTime();
        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER, requestId);
        boolean failed = false;
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException e) {
            failed = true;
            throw e;
        } finally {
            ... accessLog.atInfo().addKeyValue("http.method", ...)...log("{} {} {} {} ms requestId={} user={}", ...);
            MDC.remove(MDC_KEY);
        }
    }
```
- `@Component` — Spring Boot регистрирует фильтр в Tomcat; `HIGHEST_PRECEDENCE` — раньше фильтра
  Spring Security (порядок −100), поэтому requestId есть и у отказов 401/403 и в строках журнала
  безопасности.
- `OncePerRequestFilter` — один раз на запрос (не на forward/error-dispatch).
- Идентификатор клиента принимается, только если он короче 65 символов и без пробелов/переводов строки:
  иначе можно было бы подделать строки журнала (`X-Request-Id: x\nINFO admin logged in`) или раздуть
  его. Иначе — новый UUID.
- Заголовок ответа ставится **до** цепочки — даже если ответ зафиксирует фильтр безопасности.
- Исключение, долетевшее до контейнера, станет 500 — так и записывается.
- `MDC.remove` в `finally` — потоки Tomcat переиспользуются, иначе id «прилип» бы к следующему запросу.

Строка журнала пишется логгером `kg.course.library.access` через fluent API SLF4J 2:
`addKeyValue` даёт отдельные поля JSON в prod, текст сообщения — читаемую строку в dev.

**Имя пользователя.** К выходу из внешнего фильтра `SecurityContextHolderFilter` уже очистил контекст.
Поэтому внутри обеих цепочек стоит маленький фильтр:

```java
public static Filter rememberUser() {
    return (request, response, chain) -> {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            request.setAttribute(USER_ATTRIBUTE, auth.getName());
        }
        chain.doFilter(request, response);
    };
}
```
`SecurityConfig`: `.addFilterAfter(RequestIdFilter.rememberUser(), AnonymousAuthenticationFilter.class)`
в API- и веб-цепочке. Атрибут запроса через обёртки Spring Security доходит до исходного запроса.

### 9.2. requestId в ProblemDetail

```java
protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                         HttpStatusCode statusCode, WebRequest request) {
    String requestId = org.slf4j.MDC.get(RequestIdFilter.MDC_KEY);
    if (body instanceof ProblemDetail problem && requestId != null) {
        problem.setProperty("requestId", requestId);
    }
```
Единая точка для всех ProblemDetail: собственных обработчиков (404, 409, 413, 415, 502, 504…),
стандартных ответов `ResponseEntityExceptionHandler` (400 валидации, 405, 404 «нет ресурса») и отказов
Spring Security (401/403 приходят сюда через `AuthenticationEntryPoint`/`AccessDeniedHandler` ЛР 6).

### 9.3. requestId в других потоках

Пакетный запрос ЛР 7 выполняется в виртуальных потоках — MDC не наследуется. `BookDetailsService`
копирует контекст (после ревью):

```java
Map<String, String> mdc = MDC.getCopyOfContextMap();
... CompletableFuture.supplyAsync(() -> withMdc(mdc, () -> detailsOf(raw)), executor)
```
Строки «Запрос к Open Library: ISBN …» несут requestId исходного запроса.

### 9.4. Формат журнала

- dev: `logging.pattern.correlation=[%X{requestId:-}] ` — `[requestId]` в каждой строке:

  ```
  2026-12-07T16:24:34.380+06:00  INFO 458707 --- [library] [main] [rid-log-1] kg.course.library.access : GET /api/readers 200 11 ms requestId=rid-log-1 user=ops-librarian
  ```

- prod: `logging.structured.format.console=ecs` — JSON (Elastic Common Schema 8.11) в одну строку:

  ```json
  {"@timestamp":"2026-12-07T10:27:59.551797606Z","log":{"level":"INFO","logger":"kg.course.library.access"},
   "process":{"pid":1,"thread":{"name":"http-nio-8080-exec-3"}},"service":{"name":"library","version":"1.0-SNAPSHOT","node":{}},
   "message":"GET /api/books/9780000000002 404 5 ms requestId=demo-lab9-001 user=-",
   "requestId":"demo-lab9-001","http":{"method":"GET","status":404},"url":{"path":"/api/books/9780000000002"},
   "duration":{"ms":5},"user":{"name":"-"},"ecs":{"version":"8.11"}}
  ```

### 9.5. Что не пишется

- строка запроса (`?…`), тело, заголовки — в том числе `Authorization`; путь — только
  `request.getRequestURI()`;
- значения параметров SQL (`org.hibernate.orm.jdbc.bind` не включён даже в dev);
- секреты в отчёте о неудачном старте (`AppProperties`, глава 6).

Тест `secretsNeverLogged`: запрос с `Authorization: Bearer <фальшивый JWT>`, вход с паролем
`VerySecret-Pass-777`, `GET /api/books?password=QuerySecret-888` — ни одна из строк не встречается в
выводе приложения.

### 9.6. Тесты

`OperationsIntegrationTest`: `requestId_generatedWhenAbsent` (UUID), `requestId_takenFromHeader_andAddedToProblemDetail`,
`requestId_inSecurityRejections_andValidationErrors` (401, 403, 400 с `errors`), `unsafeRequestId_isReplaced`
(перевод строки, 65 символов), `accessLog_oneLinePerRequest_withUserAndRequestId` (`OutputCaptureExtension`,
ровно одна строка, имя `ops-librarian` и `-` для анонима), `secretsNeverLogged`.
`AuthIntegrationTest.login_wrongPasswordAndUnknownUser_giveIdenticalResponse401` теперь шлёт одинаковый
`X-Request-Id` — иначе ответы различались бы только `requestId`.

---

## 10. Задание 8. Корректная остановка

**Требование.** Приложение завершает текущие запросы при остановке (`server.shutdown=graceful`),
ожидание 20 с. Проверка: долгий пакетный запрос ЛР 7 и `docker compose stop app` — запрос завершается
успешно.

**Файлы:** `application.properties`, `compose.yaml`, `Dockerfile` (exec-форма `ENTRYPOINT`).

```properties
server.shutdown=graceful
spring.lifecycle.timeout-per-shutdown-phase=20s
```
```yaml
    stop_grace_period: 30s
```
- `server.shutdown=graceful` — по SIGTERM Tomcat закрывает приём новых подключений и ждёт активные
  запросы (в Spring Boot 4 это и значение по умолчанию, но задано явно, как требует методичка).
- `timeout-per-shutdown-phase=20s` — сколько ждать фазу остановки веб-сервера (и каждую другую фазу
  `SmartLifecycle`).
- `stop_grace_period: 30s` — Docker после SIGTERM ждёт 30 с, потом SIGKILL. По умолчанию 10 с —
  меньше 20 с приложения.

**Проверка (реальный прогон).** Чтобы пакетный запрос был долгим, Open Library подменён недоступным
адресом (`APP_OPENLIBRARY_BASE_URL=http://10.255.255.1` в `.env`): каждое обращение ждёт тайм-аут
соединения, весь пакет ограничен 5 с (`batch-timeout`).

```bash
curl -s -o out.json -w 'HTTP %{http_code} за %{time_total} с\n' -X POST $B/api/books/details/batch \
  -H 'Content-Type: application/json' -H 'X-Request-Id: graceful-check' \
  -d '{"isbns":["9785446109149","9785170906302","9785446109606","9785446111012"]}' &
sleep 1
time docker compose stop app
wait
```

```
HTTP 200 за 5.106700 с
real    0m7,461s
```

Тело ответа — четыре элемента `{"isbn":"…","details":null,"error":"Превышено время ожидания (5 с)"}`.
Журнал контейнера (ECS, выбраны поля):

```
10:05:08.597 o.s.boot.tomcat.GracefulShutdown  Commencing graceful shutdown. Waiting for active requests to complete
10:05:12.608 k.c.l.service.BookDetailsService  Пакет 4 ISBN параллельно: 5007 мс           requestId=graceful-check
10:05:12.640 kg.course.library.access          POST /api/books/details/batch 200 5093 ms requestId=graceful-check user=-
10:05:12.666 o.s.boot.tomcat.GracefulShutdown  Graceful shutdown complete
10:05:12.668 o.s.boot.tomcat.GracefulShutdown  Commencing graceful shutdown…   (сервер управления 9091)
10:05:12.669 o.s.boot.tomcat.GracefulShutdown  Graceful shutdown complete
10:05:15.304 com.zaxxer.hikari.HikariDataSource HikariPool-1 - Shutdown initiated...
```

Остановка началась на 1-й секунде запроса, Tomcat дождался ответа (4 с), только потом закрылся
контекст. Без graceful соединение было бы разорвано, клиент получил бы `curl: (52) Empty reply`.
Автотест: `ProfilesIntegrationTest.DefaultIsDev` проверяет обе настройки.

---

## 11. Дополнительное задание. Prometheus и Grafana

**Требование.** `micrometer-registry-prometheus` и конечная точка prometheus; Prometheus (опрос каждые
15 с) и Grafana в Compose; панель: запросы в секунду, p95 времени ответа, доля 5xx, выдачи по категориям.

**Файлы:** `pom.xml`, `application.properties` (гистограмма), `application-prod.properties`
(exposure), `config/SecurityConfig.java`, `compose.yaml`, `monitoring/**`, тесты
`ManagementPortIntegrationTest`, `OperationsIntegrationTest.prometheus_notExposedOnApplicationPortInDev`.

### 11.1. Приложение

- зависимость `micrometer-registry-prometheus` — Spring Boot добавляет `PrometheusMeterRegistry` и
  конечную точку `prometheus`;
- prod: `exposure.include=health,info,metrics,prometheus`; dev — без prometheus;
- `management.metrics.distribution.percentiles-histogram.http.server.requests=true` — для
  `http.server.requests` публикуются корзины `http_server_requests_seconds_bucket{le=…}`, из которых
  Prometheus считает процентили;
- правило безопасности:

  ```java
  RequestMatcher prometheusOnManagementServer = request -> request.getServletContext() != applicationServletContext
          && HttpMethod.GET.matches(request.getMethod())
          && "/actuator/prometheus".equals(request.getRequestURI());
  ```
  `applicationServletContext` — `ServletContext` основного приложения (параметр бина цепочки). Запрос на
  порт 9091 обслуживает другой Tomcat с другим `ServletContext` → `permitAll`. На основном порту
  то же правило не срабатывает, нужен ADMIN (тест `prometheus_notOpenOnApplicationPort` → 401).

### 11.2. Compose и конфигурация

`monitoring/prometheus.yml`:

```yaml
global:
  scrape_interval: 15s
  evaluation_interval: 15s
scrape_configs:
  - job_name: library
    metrics_path: /actuator/prometheus
    static_configs:
      - targets: ["app:9091"]
```

Grafana настраивается provisioning-файлами (без ручных действий в интерфейсе):
`provisioning/datasources/prometheus.yml` — источник `Prometheus` (`uid: prometheus`,
`http://prometheus:9090`), `provisioning/dashboards/library.yml` — загрузка JSON из
`/var/lib/grafana/dashboards`, `dashboards/library.json` — панель `library-lab9`. Пароль администратора
Grafana — `GRAFANA_ADMIN_PASSWORD` (обязателен), регистрация выключена. Prometheus и Grafana слушают
только `127.0.0.1`.

### 11.3. Панель «Библиотека — ЛР 9»

| Панель | PromQL |
|---|---|
| Запросов в секунду | `sum(rate(http_server_requests_seconds_count{job="library"}[1m]))` |
| Время ответа, 95-й процентиль | `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{job="library"}[5m])))` |
| Доля ответов 5xx | `sum(rate(…{status=~"5.."}[5m])) / clamp_min(sum(rate(…[5m])), 1e-9)` (`clamp_min` — без деления на 0 в простое) |
| Выдачи по категориям читателей | `sum by (category) (library_loans_issued_total{job="library"})` |

### 11.4. Проверка (реальный прогон)

После 4 выдач (`201 201 409 201`) и 120 запросов каталога:

```
Prometheus target: library http://app:9091/actuator/prometheus up (scrape 0.059 с)
RPS = 2.312
p95 = 0.0277 с
выдачи: GUEST 1, STUDENT 1, TEACHER 1
rejected: limit 1, no_copies 0, overdue 0
active = 3
```

Grafana (API `/api/search`, `/api/dashboards/uid/library-lab9`, `/api/ds/query`): папка «Библиотека»,
панель «Библиотека — ЛР 9» по адресу `/d/library-lab9/…`, источник `Prometheus http://prometheus:9090`,
4 панели, запрос «выдачи по категориям» вернул 3 серии (GUEST, STUDENT, TEACHER). Доля 5xx — 0
(ошибок 5xx в прогоне не было).

Открыть: `http://localhost:3000` (вход `GRAFANA_ADMIN_USER`/`GRAFANA_ADMIN_PASSWORD`) → Dashboards →
Библиотека → «Библиотека — ЛР 9»; Prometheus — `http://localhost:9090/targets`.

---

## 12. Ревью /critique и исправления

Ревью коммитов `a2660a2..897de1a` (архив: `~/.claude/skills/critique/runs/2026-12-07T10-40-00-lab9-commits-a2660a2-head.md`):
11 находок, критичных нет.

| Находка | Решение |
|---|---|
| БД, Prometheus, Grafana опубликованы на `0.0.0.0` — метрики и подбор пароля из сети | **исправлено**: `127.0.0.1:` у трёх портов |
| Нет `name:` в Compose — тома общие для ЛР 4–10 | **исправлено**: `name: library-lab9` |
| `/actuator/health` на каждый вызов делает HEAD к Open Library | **исправлено**: кэш результата 30 с |
| requestId теряется в виртуальных потоках batch | **исправлено**: перенос MDC |
| requestId нет на порту 9091 и в error-dispatch | **принято как ограничение**: на 9091 — только Actuator (healthcheck каждые 10 с засорил бы журнал строками доступа); error-dispatch — только запасной путь, если обработчик не записал ответ |
| Gauge при упавшей БД ждёт Hikari 30 с > тайм-аут scrape 10 с | **исправлено**: `spring.datasource.hikari.connection-timeout=3000` |
| `DB_PASSWORD` со значением по умолчанию `secret` | **исправлено**: без значения по умолчанию |
| `MANAGEMENT_PORT` переменная, а 9091 — литерал в healthcheck и prometheus.yml | **исправлено**: литерал 9091 везде |
| `SPRING_PROFILES_ACTIVE` в `.env` не действует локально | **исправлено**: убрано из `.env.example`, объяснение |
| Порт 9091 открыт на всех интерфейсах при `prod` вне Docker | **принято**: prod используется только в контейнере (README, handoff) |
| `env_file` передаёт в app все секреты `.env` | **отклонено**: методичка прямо требует «переменные загружаются из `.env`»; лишняя `GRAFANA_ADMIN_PASSWORD` видна только в `docker inspect` у владельца Docker |
| `JAVA_TOOL_OPTIONS` печатает строку не в JSON | **исправлено**: флаг в `ENTRYPOINT` |

До ревью при ручной проверке найдено и исправлено ещё одно: `@Size` на `JWT_SECRET` выводил слабый секрет
в отчёт о неудачном старте (`5068a65`).

---

## 13. Миграции БД

Новых миграций в ЛР 9 нет. Применены V1–V7 (как в ЛР 6–8): V1 init, V2 seed, V3 users (ИНН),
V4 books.version, V5 users → persons, V6 users (учётки) + `reader_card_seq`, V7 refresh_tokens.
Следующий свободный номер — **V8**. Новый метод `LoanRepository.countByReturnedOnIsNull()` — запрос без
изменения схемы.

---

## 14. Конфигурация: все параметры и переменные окружения

### 14.1. Переменные окружения (`.env`)

| Переменная | Обяз. | Умолчание | Смысл |
|---|:-:|---|---|
| `DB_PASSWORD` | да | — | пароль PostgreSQL (задаётся при первом создании тома) |
| `DB_PORT` | нет | 6767 | хост-порт БД (127.0.0.1) для запуска вне Docker |
| `POSTGRES_DB`, `POSTGRES_USER` | нет | library / library | имя БД и пользователь |
| `JWT_SECRET` | да | — | ключ HMAC SHA-256, ≥ 32 символов |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | да | — | администратор, создаётся при старте |
| `APP_PORT` | нет | 8080 | хост-порт приложения |
| `APP_STORAGE_DIR` | нет | `./storage` (в контейнере `/app/storage`) | обложки и отчёты |
| `APP_OVERDUE_CRON` | нет | `0 0 8 * * *` | отчёт о просрочках |
| `APP_DUE_SOON_CRON` | нет | `0 0 9 * * *` | напоминания читателям |
| `APP_OPENLIBRARY_BASE_URL` | нет | `https://openlibrary.org` | адрес Open Library |
| `APP_OPENLIBRARY_RETRY_DELAY` | нет | `500ms` | первая задержка повтора |
| `PROMETHEUS_PORT`, `GRAFANA_PORT` | нет | 9090 / 3000 | хост-порты (127.0.0.1) |
| `GRAFANA_ADMIN_USER` | нет | admin | вход в Grafana |
| `GRAFANA_ADMIN_PASSWORD` | да | — | пароль Grafana |
| `SPRING_PROFILES_ACTIVE` | нет | `dev` локально, `prod` в контейнере | профиль; только настоящая переменная окружения, не из `.env` |

### 14.2. Новые параметры `application*.properties`

| Параметр | Значение | Файл | Смысл |
|---|---|---|---|
| `spring.profiles.default` | dev | общий | профиль без `SPRING_PROFILES_ACTIVE` |
| `spring.datasource.hikari.connection-timeout` | 3000 | общий | ожидание соединения, мс |
| `management.endpoints.web.exposure.include` | health,info,metrics (+prometheus в prod) | общий / prod | открытые конечные точки |
| `management.endpoint.health.probes.enabled` | true | общий | liveness/readiness |
| `management.endpoint.health.show-details`, `show-components` | when-authorized | общий | детали только по роли |
| `management.endpoint.health.roles` | ADMIN | общий | роль для деталей |
| `management.endpoint.health.group.readiness.include` | readinessState,db | общий | состав readiness |
| `management.metrics.distribution.percentiles-histogram.http.server.requests` | true | общий | гистограмма для p95 |
| `logging.pattern.correlation` | `[%X{requestId:-}] ` | общий | requestId в текстовом журнале |
| `server.shutdown` | graceful | общий | корректная остановка |
| `spring.lifecycle.timeout-per-shutdown-phase` | 20s | общий | ожидание |
| `management.server.port` | 9091 | prod | порт Actuator |
| `logging.structured.format.console` | ecs | prod | JSON-журнал |
| `springdoc.api-docs.enabled`, `springdoc.swagger-ui.enabled` | true / false | dev / prod | Swagger |
| `spring.jpa.show-sql` | true / false | dev / prod | вывод SQL |
| `logging.level.kg.course.library` | debug / info | dev / prod | уровень журнала |
| `spring.thymeleaf.cache` | false | dev | шаблоны без кэша |
| `app.jwt.secret`, `app.admin.*` | `${VAR:}` | общий | пустое значение → понятная ошибка `AppProperties` |
| `spring.datasource.password` | `${DB_PASSWORD}` | общий | без значения по умолчанию |

---

## 15. Тесты

`./mvnw clean verify` (2026-12-07): **335 тестов, 0 ошибок, BUILD SUCCESS, «All coverage checks have
been met»**. В ЛР 8 было 283; добавлено 52.

| Класс | Тестов | Что проверяет | ЛР |
|---|--:|---|---|
| `config.AppPropertiesTest` | 6 | связывание и проверка `AppProperties` | 9 (з. 4) |
| `config.ProfilesIntegrationTest` (`DefaultIsDev`, `Prod`) | 2 | профили dev/prod, graceful, ECS | 9 (з. 3, 7, 8) |
| `web.OperationsIntegrationTest` | 15 | Actuator, метрики через REST, requestId, журнал, секреты | 9 (з. 5–7, доп.) |
| `web.ManagementPortIntegrationTest` | 5 | порт управления, безопасность там, prometheus без токена | 9 (з. 5, доп.) |
| `service.OpenLibraryHealthIndicatorTest` | 5 | UP/DOWN, время ответа, кэш | 9 (з. 5) |
| `service.LoanMetricsTest` | 6 | счётчики, Gauge, afterCommit | 9 (з. 6) |
| `service.OpenLibraryClientTest` | 8 (+1) | + Timer с outcome | 7, 9 |
| `service.BookDetailsServiceTest` | 4 (+1) | + перенос MDC в виртуальные потоки | 7, 9 |
| `LibraryServiceTest` | 14 | + вызовы метрик | 4, 9 |
| `security.SecurityMatrixTest` | 73 (+12) | + строки Actuator | 6, 9 |
| `security.AuthIntegrationTest` | 22 | одинаковый X-Request-Id в проверке одинаковых ответов | 6, 9 |
| `security.AdminInitializerTest` | 3 (−1) | проверку пустых значений забрал `AppPropertiesTest` | 6, 9 |
| остальные классы ЛР 2–8 | 172 | без изменений (кроме конструкторов: `AppProperties`, `MeterRegistry`) | 2–8 |

Покрытие JaCoCo (`target/site/jacoco/index.html`, порог 60 % по инструкциям и ветвям):

| Счётчик | Покрытие |
|---|--:|
| строки | **86,7 %** (1420 / 1638) |
| инструкции | 86,5 % (6862 / 7935) |
| ветви | 73,9 % (473 / 640) |

| Пакет | Строки |
|---|--:|
| `kg.course.library` | 70,3 % |
| `kg.course.library.entity` | 92,8 % |
| `kg.course.library.repository` | 98,9 % |
| `kg.course.library.service` | 92,2 % |
| `kg.course.library.web` | 91,5 % |

(`config/*` исключён из отчёта с ЛР 5.)

Тестам нужен Docker (Testcontainers `postgres:17`); переменные `JWT_SECRET`, `ADMIN_*`, `DB_PASSWORD`
задаются тестовыми значениями в `maven-surefire-plugin`. Open Library не вызывается
(`MockRestServiceServer`, `@MockitoBean`).

---

## 16. Запуск с нуля

```bash
git clone git@github.com:Atambek07/JAVA_LAB_9.git && cd JAVA_LAB_9
cp .env.example .env
# заполнить: DB_PASSWORD, JWT_SECRET (openssl rand -base64 48), ADMIN_PASSWORD, GRAFANA_ADMIN_PASSWORD
docker compose up --build -d
docker compose ps                    # app и db — (healthy)
```

| Адрес | Что |
|---|---|
| `http://localhost:8080/books` | веб-интерфейс |
| `http://localhost:8080/api/...` | REST API |
| `http://localhost:9090` | Prometheus (только с этого компьютера) |
| `http://localhost:3000` | Grafana (только с этого компьютера) |
| `docker compose exec app wget -qO- localhost:9091/actuator/health` | Actuator (порт 9091 не опубликован) |

Локально без Docker для приложения (профиль dev, Swagger на `http://localhost:8080/swagger-ui.html`,
Actuator на 8080):

```bash
docker compose up -d db
export JAVA_HOME=/home/atambek/.jdks/ms-21.0.12.1
./mvnw spring-boot:run               # .env подхватывается spring.config.import
```

Тесты: `./mvnw clean verify` (нужен запущенный Docker).

---

## 17. Известные ограничения, проблемы и долги

- **Отклонение от методички:** итоговый образ на `eclipse-temurin:21-jre-alpine`, а не `21-jre`
  (размер; согласовано с пользователем).
- **prod только в контейнере.** Вне Docker порт 9091 слушал бы все интерфейсы, а `/actuator/prometheus`
  на нём открыт без токена. `management.server.address` не задан сознательно (Prometheus в Compose
  подключается по сети).
- **requestId** нет у ответов порта управления 9091 и в строках журнала для них (фильтр зарегистрирован
  только в основном контексте) — осознанно, см. главу 12.
- Общий `/actuator/health` → 503 при недоступной Open Library (по смыслу задания: составляющая DOWN);
  healthcheck использует readiness.
- Сессии веб-интерфейса и подписки STOMP — в памяти: после перезапуска контейнера пользователи входят
  заново, клиент STOMP переподключается (как в ЛР 8).
- `env_file` передаёт в контейнер `app` все переменные `.env`, включая пароль Grafana (видно в
  `docker inspect`).
- Долги ЛР 8, перенесённые в ЛР 10: `ReportsPageController` и `DueSoonNotifier` обращаются к
  репозиториям напрямую; поиск каталога пагинирует в памяти (HHH90003004); `%`/`_` в поиске не
  экранируются; `Thread.sleep(300)` в `WebSocketIntegrationTest`.
- Старые классы ЛР 2 в корне пакета (`Library`, `LibraryReports`, `Loan`, `Reader`) — ЛР 10 требует
  строгих пакетов.
- Локальный DNS хоста не разрешает `openlibrary.org`, а DNS Docker — разрешает: в контейнере Open
  Library доступна (`openLibrary UP, 263 мс`).
