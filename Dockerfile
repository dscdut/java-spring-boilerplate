# Build the application with the Java 25 JDK.
FROM eclipse-temurin:25-jdk AS build

# Run build commands from /app.
WORKDIR /app

# Copy the Gradle wrapper script.
COPY gradlew ./

# Copy the wrapper JAR and its configuration.
COPY gradle ./gradle

# Download the configured Gradle version before copying the source.
RUN ./gradlew --version

# Copy the Gradle project settings and build script.
COPY settings.gradle.kts build.gradle.kts ./

# Copy the application source and resources.
COPY src/main ./src/main

# Build the executable JAR using a shared Gradle cache.
RUN --mount=type=cache,target=/root/.gradle/caches,sharing=locked ./gradlew bootJar --no-daemon

# Leyden needs the application and its dependencies on the ordinary JVM class path.
RUN java -Djarmode=tools -jar build/libs/spring-boot-boilerplate.jar extract --destination extracted

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY --from=build /app/extracted/ ./

# Train on the runtime JVM without production credentials, network access or migrations.
RUN --network=none JWT_SECRET="$(cat /proc/sys/kernel/random/uuid)" \
    POSTGRES_DB=training POSTGRES_USER=training POSTGRES_PASSWORD=training \
    java --add-modules=jdk.jfr -XX:+UseCompactObjectHeaders \
    -XX:AOTCacheOutput=app.aot -Dspring.context.exit=onRefresh \
    -jar spring-boot-boilerplate.jar \
    --spring.liquibase.enabled=false --spring.jpa.hibernate.ddl-auto=none \
    --spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
    --spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
    && java --add-modules=jdk.jfr -XX:+UseCompactObjectHeaders \
    -XX:AOTMode=on -XX:AOTCache=app.aot --dry-run -jar spring-boot-boilerplate.jar

EXPOSE 8080
ENTRYPOINT ["java", "--add-modules=jdk.jfr", "-XX:+UseCompactObjectHeaders", "-XX:AOTCache=app.aot", "-jar", "spring-boot-boilerplate.jar"]
