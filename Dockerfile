# syntax=docker/dockerfile:1
# ЛР 9, задание 1: многоэтапная сборка образа приложения «Библиотека».
# Сборка:  docker build -t library-app .
# Запуск вместе с БД: docker compose up --build (см. compose.yaml)

# ---------- Этап 1: сборка на полном JDK ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Сначала только описание сборки: пока pom.xml не менялся, слой с зависимостями берётся из кэша
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw
# Кэш ~/.m2 переживает пересборки (BuildKit), поэтому зависимости не качаются заново
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline

# Затем исходники: правка одного класса пересобирает только этот и следующие слои
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
    && cp target/library-*.jar app.jar \
    # Spring Boot раскладывает jar на слои: dependencies, spring-boot-loader, snapshot-dependencies, application
    && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

# ---------- Этап 2: итоговый образ только с JRE ----------
# Alpine-вариант той же Temurin 21 JRE: eclipse-temurin:21-jre (Ubuntu) сам весит 320 МБ,
# а образ должен уложиться в 300 МБ (отклонение от методички согласовано с пользователем)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Непривилегированный пользователь; каталог хранения принадлежит ему (именованный том наследует владельца)
RUN addgroup -S -g 10001 spring \
    && adduser -S -D -H -u 10001 -G spring -s /sbin/nologin spring \
    && mkdir -p /app/storage && chown spring:spring /app/storage

# Слои от редко меняющихся к часто меняющимся: зависимости раньше кода приложения
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER spring:spring

ENV SPRING_PROFILES_ACTIVE=prod \
    APP_STORAGE_DIR=/app/storage

EXPOSE 8080
# exec-форма: java — PID 1 и сам получает SIGTERM (корректная остановка, задание 8).
# Флаг памяти прямо здесь: JAVA_TOOL_OPTIONS печатал бы строку «Picked up…» мимо JSON-журнала.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
