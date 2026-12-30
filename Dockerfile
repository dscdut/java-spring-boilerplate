FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

COPY gradlew ./
COPY gradle ./gradle
RUN ./gradlew --version

COPY settings.gradle.kts build.gradle.kts ./
COPY src/main ./src/main
RUN --mount=type=cache,target=/root/.gradle/caches,sharing=locked ./gradlew bootJar --no-daemon

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY --from=build /app/build/libs/spring-boot-boilerplate.jar ./
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "spring-boot-boilerplate.jar"]
