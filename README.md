# Spring Boot Boilerplate

<p align="center">
  <a href="https://www.django-rest-framework.org/" target="blank"><img src="https://github.com/dscdut/java-spring-boilerplate/assets/92385045/2a8bc7c9-207b-4cbd-bba2-43151730731e" width="400" alt="Spring Boot Logo" /></a>
</p>

_Spring Boot Boilerplate_ is a **starter kit** designed to help you quickly get started with building a Spring Boot application. This project provides a simple and useful template that incorporates various essential technologies and configurations.

For the optional MoMo payment example, switch to the `example/momo` branch with `git switch example/momo`.

See [Project Structure](#project-structure) for a domain template and a worked account feature.

## Technologies Used

- **Java (v25) & Gradle (v9.9.2)**: Modern runtime and build toolchain (`io.spring.dependency-management` v1.1.7).
- **Spring Boot (v4.2.0)**: Simplifies the development of Spring applications (`spring-boot-starter-webmvc`, `spring-boot-starter-test`, `spring-boot-starter-webmvc-test`).
- **Spring Boot Actuator (v4.2.0)**: Exposes application health and monitoring endpoints.
- **Spring Data JPA (v4.2.0 / Hibernate v7.4.15.Final)**: Provides easy integration with relational databases using Jakarta Persistence (JPA).
- **Spring Validation (v4.2.0)**: Handles validation of Java Beans and records using Jakarta Validation.
- **Spring Security (v7.2.0) + Auth0 Java JWT (v4.6.2)**: Secures your application with stateless JWT-based authentication.
- **PostgreSQL JDBC Driver (v42.7.14)**: Connects the application to PostgreSQL relational databases.
- **MapStruct (v1.6.3)**: Simplifies mapping between entities and DTOs (with `lombok-mapstruct-binding` v0.2.0).
- **Lombok (v1.18.48)**: Reduces boilerplate code by generating getters, setters, constructors, and loggers.
- **Swagger / Springdoc OpenAPI (v3.2.1)**: Generates OpenAPI 3 documentation and serves Swagger UI (`springdoc-openapi-starter-webmvc-ui`).
- **Testcontainers PostgreSQL (v2.0.5), JUnit Platform (v6.1.3) & ArchUnit (v1.4.1)**: Runs automated integration and architecture tests against PostgreSQL and compiled Java packages.

## Project Structure

Production packages under `src/main/java/com/gdsc/boilerplate/springboot`:

```text
├── account/
│   ├── application/      Use cases, transaction boundaries, AccountView
│   ├── contract/         Public API exposed to other domains
│   ├── error/            Domain error codes & exception handler
│   ├── model/            Entities, business rules & domain exceptions
│   ├── persistence/      Repositories, write handling & lookup adapters
│   └── web/              Controllers, DTOs, mappers & route security policy
│       ├── admin/
│       ├── profile/
│       └── registration/
├── access/
│   ├── bearer/           JWT request filter & 401/403 handlers
│   ├── error/            Auth exceptions & exception handler
│   ├── login/            Login use case & UserDetails lookup
│   ├── token/            JWT signing, verification & properties
│   └── web/              Login endpoint & DTOs
├── bootstrap/            Spring wiring & global fallback error handler
├── platform/
│   ├── config/           Typed configuration properties
│   ├── http/             ApiResponse, PageDto, pagination & error contracts
│   ├── persistence/      Shared JPA audit base entity
│   └── security/         Password policy & security customizer interface
└── SpringBootBoilerplateApplication.java
```

### How the pieces fit together

**Top-level modules**

| Module | Role | Allowed dependencies |
| --- | --- | --- |
| `account/` | User lifecycle, profiles, roles & admin actions | `platform` |
| `access/` | Login, JWT tokens & bearer authentication | `account.contract`, `platform` |
| `platform/` | Shared technical primitives (zero business logic) | Frameworks only |
| `bootstrap/` | App wiring, `SecurityFilterChain` & fallback error handler | All modules (wiring only) |

**Inside each domain**

- **`model/`** — Aggregates, business rules (`User.register`, `User.ensureDeletable`), and domain exceptions.
- **`application/`** — Use cases (`*Service`) and `@Transactional` boundaries; returns `AccountView` without touching HTTP or SecurityContext.
- **`persistence/`** — Spring Data repositories, DB conflict handling (`AccountWriter`), and `contract/` adapters.
- **`error/`** — Domain `ErrorDescriptor` enum and `@RestControllerAdvice` mapping exceptions to HTTP responses.
- **`web/`** — REST controllers, request/response DTOs, validation, mappers, and route rules (`SecurityPolicyCustomizer`).
- **`contract/`** — Minimal public interfaces and projections shared across domains (`AccountLookup`, `AccountPolicy`).

In `access/`, `token/` is pure JWT logic, while `login/` and `bearer/` stay independent of each other. All boundaries are enforced by [ArchitectureTest](src/test/java/com/gdsc/boilerplate/springboot/architecture/ArchitectureTest.java).

For example, `PUT /users` flows through `account/web/profile/ProfileController` → `account/application/ProfileService` → `account/model/User`.

### Adding a domain

Add a new business capability under `com.gdsc.boilerplate.springboot.<domain>` (e.g. `catalog`). If a feature modifies an existing aggregate, keep it inside the owning domain.

```text
src/main/java/com/gdsc/boilerplate/springboot/<domain>/
├── model/          Aggregate, rules & domain exceptions
├── application/    Use cases & transaction boundaries
├── error/          ErrorDescriptor enum & @RestControllerAdvice
├── web/            Controllers, DTOs & SecurityPolicyCustomizer
├── persistence/    Repositories & database adapters
└── contract/       Optional public API for other domains
```

1. Put business rules on the aggregate in `model/` ([User](src/main/java/com/gdsc/boilerplate/springboot/account/model/User.java)).
2. Orchestrate load → rule → save in `application/` ([ProfileService](src/main/java/com/gdsc/boilerplate/springboot/account/application/ProfileService.java)).
3. Expose HTTP endpoints, validation, and route permissions in `web/` ([ProfileController](src/main/java/com/gdsc/boilerplate/springboot/account/web/profile/ProfileController.java)), and domain error mapping in `error/`.
4. Test rules in `<domain>/model/`, test HTTP/PostgreSQL behavior end-to-end, document the contract ([API contract](docs/api-contract.md)), and add boundary checks in [ArchitectureTest](src/test/java/com/gdsc/boilerplate/springboot/architecture/ArchitectureTest.java).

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
      ddl-auto: validate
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

Set anonymous routes in `security.public-post-paths` (POST only) and `security.public-paths` (all methods). The role checks on `/admin/**`, `GET /users` and `PUT /users` take priority. Roles use the seeded names `ADMIN` and `MEMBER`. Deployments that previously customized `APP_ROLE_ADMIN` or `APP_ROLE_MEMBER` should verify their stored role assignments before upgrading.

Set `CORS_ALLOWED_ORIGINS` to the comma-separated origins of your browser clients. The default profile allows same-origin use. The local profile also allows `http://localhost:3000` and `http://localhost:8080`. Credentialed cross-origin requests require explicit origins. [Security settings](src/main/resources/application.yaml)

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

To run the backend from Gradle with Swagger UI, start only the database service in Compose. When switching from a running full Compose stack, run `docker compose stop backend` first to free port 8080.

```sh
set -a; . ./.env; set +a
docker compose up -d --wait db
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

## Using Swagger

Once the application is running (with the `local` profile or `SWAGGER_ENABLED=true`), you can access the Swagger UI at:

```sh
http://localhost:8080/api-docs
```

## API reference

With Swagger enabled, open `http://localhost:8080/api-docs` for the interactive API or `http://localhost:8080/v3/api-docs` for raw OpenAPI JSON. See [docs/api-contract.md](docs/api-contract.md) and [docs/testing.md](docs/testing.md) for endpoint contracts and testing guidelines.

## License

This project is licensed under the Apache License 2.0. See the LICENSE file for details.
