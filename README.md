# Spring Boot Boilerplate

<p align="center">
  <a href="https://www.django-rest-framework.org/" target="blank"><img src="https://github.com/dscdut/java-spring-boilerplate/assets/92385045/2a8bc7c9-207b-4cbd-bba2-43151730731e" width="400" alt="Spring Boot Logo" /></a>
</p>

_Spring Boot Boilerplate_ is a **starter kit** designed to help you quickly get started with building a Spring Boot application. This project provides a simple and useful template that incorporates various essential technologies and configurations.

## Technologies Used

- **Java (v25) & Gradle (v9.9.2)**: Modern runtime and build toolchain (`io.spring.dependency-management` v1.1.7).
- **Spring Boot (v4.2.0)**: Simplifies the development of Spring applications (`spring-boot-starter-webmvc`, `spring-boot-starter-test`, `spring-boot-starter-webmvc-test`).
- **Spring Boot Actuator (v4.2.0)**: Exposes application health and monitoring endpoints.
- **Spring Data JPA (v4.2.0 / Hibernate v7.4.15.Final)**: Provides easy integration with relational databases using Jakarta Persistence (JPA).
- **Spring Validation (v4.2.0)**: Handles validation of Java Beans and records using Jakarta Validation.
- **Spring Security (v7.2.0) + Auth0 Java JWT (v4.6.2)**: Secures your application with stateless JWT-based authentication.
- **PostgreSQL JDBC Driver (v42.7.14)**: Connects the application to PostgreSQL relational databases.
- **MapStruct (v1.5.3.Final)**: Simplifies mapping between entities and DTOs (with `lombok-mapstruct-binding` v0.2.0).
- **Lombok (v1.18.48)**: Reduces boilerplate code by generating getters, setters, constructors, and loggers.
- **Swagger / Springdoc OpenAPI (v3.2.1)**: Generates OpenAPI 3 documentation and serves Swagger UI (`springdoc-openapi-starter-webmvc-ui`).
- **OkHttp (v3.14.9)**: Sends HTTP requests to the MoMo payment gateway API.
- **Gson (v2.14.0)**: Serializes and deserializes JSON payloads for MoMo API integration.
- **Apache Commons Codec (v1.22.1)**: Encodes and decodes Base64 data for MoMo payment signing and encryption.
- **Testcontainers PostgreSQL (v2.0.5) & JUnit Platform (v6.1.3)**: Runs automated integration tests against real PostgreSQL containers in Docker.

## Project Structure

The project follows a standard Gradle project layout:

```sh
spring-boot-boilerplate
├── src
│   ├── main
│   │   ├── java
│   │   │   └── com/gdsc/boilerplate/springboot
│   │   │       ├── configuration
│   │   │       ├── controller
│   │   │       ├── dto
│   │   │       ├── exceptions
│   │   │       ├── maper
│   │   │       ├── model
│   │   │       ├── payment
│   │   │       ├── repository
│   │   │       ├── security
│   │   │       ├── service
│   │   │       ├── utils
│   │   │       └── SpringBootBoilerplateApplication.java
│   │   └── resources
│   │       ├── application.yaml
│   │       ├── application-local.yaml
│   │       └── messages
│   └── test
│       └── java
│           └── com/gdsc/boilerplate/springboot
├── .env.example
├── build.gradle.kts
├── settings.gradle.kts
└── gradlew
```

## Customization

### Token Information

You can customize the JWT token information such as secret key, issuer, and expiration minutes in the [_application.yaml_](src/main/resources/application.yaml) file (or via environment variables defined in [_.env.example_](.env.example)).

```yaml
jwt:
  issuer: ${JWT_ISSUER:}
  secretKey: ${JWT_SECRET:}
  expirationMinute: ${JWT_EXPIRATION_MINUTES:10}
```

### Database Connection

You can customize the database connection information and virtual threads setting in the [_application.yaml_](src/main/resources/application.yaml) file.

```yaml
spring:
  threads:
    virtual:
      enabled: ${VIRTUAL_THREADS_ENABLED:true}
  datasource:
    url: jdbc:postgresql://${POSTGRES_DB_SERVER_ADDRESS:localhost}:${POSTGRES_DB_SERVER_PORT:${POSTGRES_HOST_PORT:5432}}/${POSTGRES_DB}
    username: ${POSTGRES_USER}
    password: ${POSTGRES_PASSWORD}
  jpa:
    hibernate:
      ddl-auto: update
```

### Swagger Configuration

You can customize Swagger settings in the [_application.yaml_](src/main/resources/application.yaml) file. Swagger is disabled by default and enabled in [_application-local.yaml_](src/main/resources/application-local.yaml) or when `SWAGGER_ENABLED=true`.

```yaml
springdoc:
  api-docs:
    enabled: ${SWAGGER_ENABLED:false}
    version: OPENAPI_3_0
  swagger-ui:
    enabled: ${SWAGGER_ENABLED:false}
    path: /api-docs

swagger:
  contact-name: GDGoC DUT
  contact-mail: dsc.dut@gmail.com
  contact-url: https://dut.gdsc.dev/
  app-name: Spring Boot Boilerplate Project
  app-description: "Spring Boot Boilerplate is a starter kit. This project includes : Spring Boot(4.2.0), Spring Data JPA, Spring Validation, Spring Security + JWT Token, PostgreSQL, Mapstruct, Lombok, Swagger"
  app-version: 1.0.0
  app-license-url: https://www.apache.org/licenses/LICENSE-2.0.html
  app-license: Apache 2.0
```

### Security Configuration

You can customize which endpoints are accessible without token information in the [_SecurityConfiguration.java_](src/main/java/com/gdsc/boilerplate/springboot/configuration/SecurityConfiguration.java) file.

## Running the Application

### Prerequisites

- Docker: Make sure Docker and Docker Compose are installed and running.
- Java: Ensure you have Java 25 installed.
- Gradle: The included Gradle Wrapper (`./gradlew`, Gradle 9.9.2) is ready to use without a global installation.

### Deploy with docker

Copy `.env.example` to `.env`, set `POSTGRES_PASSWORD` and `JWT_SECRET` (for example with `openssl rand -hex 32`), and start the containers in detached mode:

```sh
cp .env.example .env
docker compose up -d --build
```

## Build the Project

Navigate to the root of the project and run the following command to build and verify the project:

```sh
./gradlew clean check bootJar
```

## Run the Application

Load `.env` into your shell environment and run the packaged JAR from `build/libs/`:

```sh
set -a; . ./.env; set +a
java -jar build/libs/spring-boot-boilerplate.jar
```

Or run locally with the `local` profile (enables Swagger UI):

```sh
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

## Using Swagger

Once the application is running (with the `local` profile or `SWAGGER_ENABLED=true`), you can access the Swagger UI at:

```sh
http://localhost:8080/api-docs
```

## Design API

```sh
https://gdsc-boilerplate-swagger-docs-api-latest.onrender.com/
```

This provides interactive documentation for your API endpoints. You can also check [docs/api-contract.md](docs/api-contract.md) and [docs/testing.md](docs/testing.md) for endpoint contracts and testing guidelines.

## License

This project is licensed under the Apache License 2.0. See the LICENSE file for details.
