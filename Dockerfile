FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

COPY gradlew ./
COPY gradle ./gradle
RUN ./gradlew --version

COPY settings.gradle.kts build.gradle.kts ./
COPY src/main ./src/main
RUN --mount=type=cache,target=/root/.gradle/caches,sharing=locked \
    ./gradlew bootJar --no-daemon

FROM build AS extract
RUN java -Djarmode=tools -jar build/libs/spring-boot-boilerplate.jar \
    extract --destination extracted

FROM eclipse-temurin:25-jre-alpine AS runtime
RUN apk upgrade --no-cache
WORKDIR /app
EXPOSE 8080

# Cache training and startup must use the same object layout.
ARG COMPACT_HEADERS=false
RUN case "$COMPACT_HEADERS" in \
        true) echo -XX:+UseCompactObjectHeaders ;; \
        false) : ;; \
        *) echo "COMPACT_HEADERS must be true or false" >&2; exit 1 ;; \
    esac > jvm.args

FROM runtime AS aot
COPY --from=extract /app/extracted/ ./

# Train offline with temporary credentials and no database.
RUN --network=none \
    JWT_SECRET="$(cat /proc/sys/kernel/random/uuid)" \
    POSTGRES_DB=training POSTGRES_USER=training POSTGRES_PASSWORD=training \
    java @jvm.args \
        -XX:AOTCacheOutput=app.aot \
        -Dspring.context.exit=onRefresh \
        -jar spring-boot-boilerplate.jar \
        --spring.liquibase.enabled=false \
        --spring.jpa.hibernate.ddl-auto=none \
        --spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
        --spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false

# Fail the build if the runtime JVM cannot load the cache.
RUN --network=none java @jvm.args \
    -XX:AOTMode=on -XX:AOTCache=app.aot \
    --dry-run -jar spring-boot-boilerplate.jar

ENTRYPOINT ["java", "@jvm.args", "-XX:AOTCache=app.aot", "-jar", "spring-boot-boilerplate.jar"]

# Keep the plain image last so default builds skip extraction and training.
FROM runtime AS plain
COPY --from=build /app/build/libs/spring-boot-boilerplate.jar ./
ENTRYPOINT ["java", "@jvm.args", "-jar", "spring-boot-boilerplate.jar"]
