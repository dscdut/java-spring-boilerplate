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

# Use the Java 25 JRE for the runtime image.
FROM eclipse-temurin:25-jre

# Run the application from /app.
WORKDIR /app

# Copy the executable JAR from the build stage.
COPY --from=build /app/build/libs/spring-boot-boilerplate.jar ./spring-boot-boilerplate.jar

# Declare the HTTP port used by the application.
EXPOSE 8080

# Start the Spring Boot application.
ENTRYPOINT ["java", "-jar", "spring-boot-boilerplate.jar"]
