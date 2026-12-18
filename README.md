# Spring Boot Boilerplate

<p align="center">
  <a href="https://www.django-rest-framework.org/" target="blank"><img src="https://github.com/dscdut/java-spring-boilerplate/assets/92385045/2a8bc7c9-207b-4cbd-bba2-43151730731e" width="400" alt="Spring Boot Logo" /></a>
</p>

_Spring Boot Boilerplate_ is a **starter kit** designed to help you quickly get started with building a Spring Boot application. This project provides a simple and useful template that incorporates various essential technologies and configurations.

For the optional MoMo payment example, switch to the `example/momo` branch with `git switch example/momo`.

See [Project Structure](#project-structure) for a domain template and a worked account feature.

## Technologies Used

- **Java (v25) & Gradle (v9.9.2)**: Modern runtime and build toolchain (`io.spring.dependency-management` v1.1.7).
- **Spotless (v8.12.0) & Eclipse JDT (4.42)** format and check Java sources. [Java formatting](#java-formatting)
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
├── iam/                  Identity and access management
│   ├── application/
│   │   ├── dto/          AccountView
│   │   ├── port/         Authentication and token issuance
│   │   ├── usecase/      Interfaces for web adapters
│   │   └── service/      Registration, profiles, administration and login
│   ├── domain/
│   │   ├── model/        Users, roles and account rules
│   │   └── exception/    Account errors
│   └── infrastructure/
│       ├── bearer/       Incoming JWT filter and 401/403 handlers
│       ├── login/        Spring Security credential authentication
│       ├── persistence/  Spring Data queries, locking and write adapters
│       ├── token/        JWT signing, verification and configuration
│       └── web/
│           ├── registration/  Register a member
│           ├── login/     Exchange credentials for a token
│           ├── profile/   Update the signed-in member
│           ├── admin/     List, update and delete accounts
│           ├── user/     User response types and their MapStruct mapper
│           └── error/    Account errors mapped to HTTP
├── bootstrap/            Application-wide Spring wiring and fallback error handler
├── shared/               Common config, HTTP types, JPA audit fields and security helpers
└── Application.java
```

### Dependency boundaries

IAM owns both account lifecycle and authentication. At login, the adapter loads
the account ID, password hash and current role name by email. It builds Spring
Security `UserDetails` with the account ID as the username. For bearer requests, the filter uses the verified
user ID as its principal and reads only the current role name from `UserRepository`.

`bootstrap` assembles the application. For example, `SecurityConfig` wires
the IAM bearer filter into Spring Security. Keep module-independent config,
HTTP types, audit fields and security helpers in `shared`.

Web adapters call use-case interfaces. Application services use domain code
and can call their own module's Spring Data repositories and write adapters
directly. IAM uses ports for authentication and token generation. Keep HTTP
types in the web adapter and persistence code in infrastructure. Domain
entities can use JPA annotations and must remain independent of adapters.

### Trace a registration

1. [RegistrationController](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/registration/RegistrationController.java) receives `POST /auth/register`, validates the request and returns the HTTP response.
2. [RegistrationService](src/main/java/com/gdsc/boilerplate/springboot/iam/application/service/RegistrationService.java) computes the BCrypt hash before opening the write transaction. The transaction covers the role lookup and insert. PostgreSQL enforces email uniqueness on insert, including concurrent registrations.
3. [User.register](src/main/java/com/gdsc/boilerplate/springboot/iam/domain/model/User.java) enforces the new account's role and password-hash rules.
4. The service saves the user through [UserWriter](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/persistence/UserWriter.java) and [UserRepository](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/persistence/UserRepository.java), flushing the write and translating a duplicate email into an account error.

[UserTest](src/test/java/com/gdsc/boilerplate/springboot/iam/domain/model/UserTest.java) checks the domain rules. [AuthenticationIT](src/test/java/com/gdsc/boilerplate/springboot/integration/AuthenticationIT.java) exercises the HTTP contract against PostgreSQL. [ProfileConcurrencyIT](src/test/java/com/gdsc/boilerplate/springboot/integration/ProfileConcurrencyIT.java) checks competing writes against the same unique constraint.

### Add a use case to IAM

For example, to let an administrator list accounts by role, add a query parameter to [AccountListController](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/admin/AccountListController.java). Expose it on `AccountListUseCase`, implement it in `AccountListService`, and add the query method to `UserRepository` in `iam/infrastructure/persistence`. Keep request parameters and response mapping in the web package.

Cover the filter and pagination through HTTP in `src/test/java/com/gdsc/boilerplate/springboot/integration`. Run `./gradlew test --tests '*AuthenticationIT'`. For a new domain rule, put its unit test in the matching `iam/domain` test package.

### Adding a bounded context

1. Put a distinct capability next to `iam`. For example, a `payment` module can own a `payment/domain/model/Payment` and a `payment/application/service/RecordPaymentService`. Keep the transaction on the application service.
2. Put repositories in `payment/infrastructure/persistence` and HTTP endpoints and request DTOs in `payment/infrastructure/web`. Use `payment/application/port` for contracts such as an external payment gateway.
3. When another module needs payment status, publish the lookup interface and its result in `payment/application/api`. The caller imports that API. Each module owns its entities, repositories and HTTP types.
4. For a schema change, add a new Liquibase changeset under `src/main/resources/db/changelog/sql`. Include it in [the master changelog](src/main/resources/db/changelog/db.changelog-master.yaml). Put domain tests in the matching `payment/domain` test package and HTTP/database tests in `integration`.
5. Run `./gradlew test --tests '*ArchitectureTest'` to check package placement and imports. [ArchitectureTest](src/test/java/com/gdsc/boilerplate/springboot/architecture/ArchitectureTest.java) discovers modules by their top-level package. Run `./gradlew clean check bootJar` to verify the application. See the [testing guide](docs/testing.md) and [API contract guide](docs/api-contract.md) for test and endpoint examples.

## Customization

### Token Information

You can customize the JWT token information such as secret key, issuer, and expiration minutes in the [_application.yaml_](src/main/resources/application.yaml) file (or via environment variables defined in [_.env.example_](.env.example)).

```yaml
jwt:
  issuer: ${JWT_ISSUER:}
  secretKey: ${JWT_SECRET:}
  expirationMinute: ${JWT_EXPIRATION_MINUTES:10}
```

Use a randomly generated secret of at least 32 UTF-8 bytes for HS256.
`JWT_MIN_SECRET_BYTES` can raise this minimum. A shorter key prevents startup
even if the configured threshold is lower. Clients discard access tokens on
sign-out. Tokens remain valid until expiry unless the account is removed.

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

Set anonymous routes in `security.public-post-paths` (POST only) and `security.public-paths` (all methods). The role checks on `/admin/**`, `GET /users`, `HEAD /users` and `PUT /users` take priority. Roles use the seeded names `ADMIN` and `MEMBER`. Deployments that previously customized `APP_ROLE_ADMIN` or `APP_ROLE_MEMBER` should verify their stored role assignments before upgrading.

Set `CORS_ALLOWED_ORIGINS` to the comma-separated origins of your browser clients. The default profile allows same-origin use. The local profile also allows `http://localhost:3000` and `http://localhost:8080`. Credentialed cross-origin requests require explicit origins. [Security settings](src/main/resources/application.yaml)

## Running the Application

### Prerequisites

- Docker: Make sure Docker and Docker Compose are installed and running.
- Java: Ensure you have Java 25 installed.
- Gradle: The included Gradle Wrapper (`./gradlew`, Gradle 9.9.2) is ready to use without a global installation.

### Deploy with docker

Compose runs PostgreSQL 16, the same major version as the integration tests.
The `postgres_data` volume keeps the database across `docker compose down` and
`up` when you use the same Compose project name.

**Existing Compose databases.** Before recreating the old container, record its
mounted volume and PostgreSQL version. Stop application writes and take a
verified backup. The previous Compose file used an anonymous volume. For an
existing PostgreSQL 16 database, map `postgres_data` to that volume with
`external: true` and its exact `name` in a Compose override. For another major
version, keep the old image and volume together until you have tested a logical
migration to the target version. Verify the application data before resuming writes.

Copy `.env.example` to `.env`, set `POSTGRES_PASSWORD` and `JWT_SECRET` (for example with `openssl rand -hex 32`), and start the containers in detached mode:

```sh
cp .env.example .env
docker compose up -d --build
```

### JVM startup and profiling

Docker, Gradle `bootRun` and tests use compact object headers on HotSpot 25.
HTTP requests use virtual threads by default. Set `VIRTUAL_THREADS_ENABLED=false`
to compare platform threads. The Docker build also trains and verifies a
Project Leyden AOT cache on the Temurin 25 Alpine JRE with network access disabled.
Check musl compatibility before adding native libraries or monitoring agents.
Only training skips Liquibase and schema validation. For a standalone
`bootJar`, pass `-XX:+UseCompactObjectHeaders` before `-jar` to match the layout.

The Compose example uses four JIT compiler threads, a 3× compilation
threshold and a 192 MiB initial heap. Repeat the [mixed workload](docs/performance.md#peak-rss-and-login-percentiles)
under your deployment's CPU and memory limits before adopting the profile.
Remove `-Xms192m` from `APP_JVM_OPTIONS` for tighter memory limits. Clear
the variable to restore JVM defaults. Existing `.env` files and standalone
JARs keep their own settings.

See [Java 25 LTS optimization results](docs/optimization.md) for the before-and-after
measurements and [the performance guide](docs/performance.md) to reproduce them.

## Java formatting

Java sources use four-space indentation and a 100-character limit. Package and
import declarations stay on one line and may exceed the limit. Short calls can
stay on one line. For a multiline method declaration or call, put each parameter
or argument on its own line. Align the closing parenthesis with the start of the
statement and keep a short `throws` clause on that line. In a multiline
`catch`, align each `|` with the first exception type. Use a blank line between
logical steps, as before the final `chain.doFilter` call in
[JwtAuthFilter](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/bearer/JwtAuthFilter.java).

Gradle applies the same rules to production and test sources. You can also import
the [formatter profile](gradle/eclipse-formatter.xml) into Eclipse.

| From the project root | When to use it |
| --- | --- |
| `./gradlew spotlessApply` | Format Java files after editing. Review the diff before committing. |
| `./gradlew spotlessCheck` | Check formatting without editing files. |

If Spotless reports `line-length` after formatting, wrap the reported line manually
and rerun `./gradlew spotlessCheck`.

## Build the Project

Run the full build from the project root. The `check` task runs Spotless and the tests,
and `bootJar` creates the executable JAR.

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
