# Spring Boot Boilerplate

This template provides a REST API for user accounts.
Members can edit their profiles. Administrators can list accounts, change roles and delete member accounts.

[Docker setup](#deploy-with-docker) · [Local development](#local-development) · [Project structure](#project-structure) · [API contract](docs/api-contract.md) · [Testing guide](docs/testing.md)

## Technology stack

| Purpose | Technologies |
| --- | --- |
| Application | Java 25, Spring Boot 4.2.1, Spring MVC, Jakarta Validation |
| Security | Spring Security, Auth0 `java-jwt`, BCrypt |
| Database | [PostgreSQL](docker-compose.yml), Spring Data JPA, Hibernate, HikariCP |
| Schema migrations | [Liquibase](src/main/resources/db/changelog/db.changelog-master.yaml) |
| API documentation | springdoc-openapi, Swagger UI |
| Health and metrics | Spring Boot Actuator, Micrometer |
| Code generation | Lombok, MapStruct |
| Testing | JUnit Jupiter, Testcontainers, ArchUnit, Spring Modulith |
| [Build](build.gradle.kts) and refactoring | [Gradle 9.9.2](gradle/wrapper/gradle-wrapper.properties) (Kotlin DSL), [OpenRewrite](docs/testing.md#8-refactoring-with-openrewrite) (on demand) |
| [Code quality](#formatting-and-code-quality) | Spotless, Error Prone, NullAway, JSpecify, Checkstyle, PMD, SpotBugs |
| Containers and [CI](.github/workflows/ci.yml) | Docker, Docker Compose, GitHub Actions, Trivy |

## Deploy with Docker

Use Docker Compose, OpenSSL and curl. Run the commands from the project root in a POSIX shell.
The [Dockerfile](Dockerfile) uses the Gradle wrapper to build the API.

### Prepare the environment

For a new installation, create `.env` from [`.env.example`](.env.example).

```sh
test -f .env || cp .env.example .env
```

Generate a separate value for each secret with `openssl rand -hex 32`.
Set `POSTGRES_PASSWORD` and `JWT_SECRET` in `.env`. Keep this file private.

### Start the API

```sh
docker compose up -d --build
curl -fsS --retry 30 --retry-all-errors --retry-delay 2 --max-time 3 \
  http://127.0.0.1:8080/actuator/health
```

The health check must return `{"status":"UP"}`. If it fails, run `docker compose logs --tail 100 backend db`.

Compose binds the API (8080) and PostgreSQL (5432) to `127.0.0.1`.
Use `APP_HOST_PORT` and `POSTGRES_HOST_PORT` to change these ports.
Run `docker compose down` to stop both services.
Compose retains the database in `postgres_data` if you keep the same project name.

## Local development

Use JDK 25 and Docker Compose. [Prepare the environment](#prepare-the-environment) first.
The shell executes the contents of `.env`. Use only a file that you trust.

```sh
docker compose stop backend
docker compose up -d --wait db
set -a
. ./.env
set +a
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

The [local profile](src/main/resources/application-local.yaml) enables
[Swagger UI](http://localhost:8080/api-docs) and [OpenAPI](http://localhost:8080/v3/api-docs).
Compose disables both by default. Set `SWAGGER_ENABLED` to change this behavior.

## API access

1. [Register a member](docs/api-contract.md#3-worked-example--register-a-member) with `POST /auth/register`.
2. Send the email and password as JSON to `POST /auth/login`.
3. For protected requests, send the JSON Web Token (JWT) from `data.token` in the `Authorization: Bearer <token>` header.

The API checks the current role on each protected request. It rejects tokens for deleted accounts.
At logout, discard the token on the client. The server does not revoke the token.
See the [route table](docs/api-contract.md#4-current-route-reference-and-core-rules) for permissions, pagination and errors.

<details>
<summary>Create the first administrator or recover access</summary>

Liquibase creates the `MEMBER` and `ADMIN` roles. Registration always creates a `MEMBER` account.
For initial access or recovery, an authorized database administrator must assign the `ADMIN` role.

**Check the account owner before you grant access.** An email address alone does not prove ownership.
Match both the account ID and email against the registration response.
Existing tokens gain the new permissions immediately.

Check that `GET /users` returns HTTP `200` for the new administrator before you revoke previous access.
The API rejects attempts to delete an administrator or demote the last administrator.

</details>

## Project structure

The tree shows two example changes. Add an optional role filter to `GET /users` inside `iam`,
or create a sibling module for `POST /payments`. A `+` marks a proposed file or an entire new directory.

```text
.
├── src/
│   ├── main/
│   │   ├── java/com/gdsc/boilerplate/springboot/
│   │   │   ├── Application.java                                # Entry point
│   │   │   ├── bootstrap/                                      # Spring configuration
│   │   │   ├── iam/                                            # Identity and access management
│   │   │   │   ├── domain/                                     # Entities and account rules
│   │   │   │   ├── application/
│   │   │   │   │   ├── usecase/AccountListUseCase.java         # Add role to getPage
│   │   │   │   │   └── service/AccountListService.java         # Pass the filter to the query
│   │   │   │   └── infrastructure/
│   │   │   │       ├── web/admin/AccountListController.java    # Read ?role=MEMBER
│   │   │   │       └── persistence/UserRepository.java         # Filter both rows and total
│   │   │   ├── + payment/                                      # Add POST /payments
│   │   │   │   ├── domain/model/Payment.java                   # Payment rules
│   │   │   │   ├── application/
│   │   │   │   │   ├── usecase/RecordPaymentUseCase.java       # Define the operation
│   │   │   │   │   └── service/RecordPaymentService.java       # Run the transaction
│   │   │   │   └── infrastructure/
│   │   │   │       ├── persistence/PaymentRepository.java      # Store payments
│   │   │   │       └── web/
│   │   │   │           ├── PaymentSecurityPolicy.java          # Restrict access
│   │   │   │           ├── PaymentController.java              # Call RecordPaymentUseCase
│   │   │   │           ├── RecordPaymentRequest.java           # Validate input
│   │   │   │           └── PaymentResponse.java                # Shape the response
│   │   │   └── shared/                                         # HTTP, security and audit types
│   │   └── resources/                                          # Application settings and messages
│   │       └── db/changelog/
│   │           ├── db.changelog-master.yaml                    # Include the new changeset
│   │           └── + sql/005-create-payments.sql               # Create the payments table
│   └── test/java/com/gdsc/boilerplate/springboot/
│       ├── architecture/                                       # Enforce module boundaries
│       ├── + payment/domain/model/PaymentTest.java             # Test payment rules
│       └── integration/
│           ├── AuthenticationIT.java                           # Check filtered pages and totals
│           ├── + PaymentIT.java                                # Check writes and permissions
│           └── OpenApiIT.java                                  # Verify both API contracts
├── docs/                                                       # API contract and testing guide
├── gradle/                                                     # Gradle wrapper and quality rules
├── .github/workflows/                                          # Continuous integration
├── .env.example                                                # Environment variables
├── build.gradle.kts                                            # Dependencies and build tasks
├── docker-compose.yml                                          # API and PostgreSQL services
└── Dockerfile                                                  # Plain and AOT images
```

### Develop a feature

Keep HTTP requests and responses in `infrastructure/web`. Controllers call interfaces in `application/usecase`.
Services in `application/service` control transactions. Repositories belong in `infrastructure/persistence`.

For `POST /auth/register`, [`RegistrationController`](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/registration/RegistrationController.java)
passes the request data to [`RegistrationUseCase`](src/main/java/com/gdsc/boilerplate/springboot/iam/application/usecase/RegistrationUseCase.java).
[`RegistrationService`](src/main/java/com/gdsc/boilerplate/springboot/iam/application/service/RegistrationService.java)
hashes the password before the transaction. PostgreSQL enforces email uniqueness during the insert.

- For a new IAM endpoint, check the [access rules](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/AccountSecurityPolicy.java).
  Update the [API contract](docs/api-contract.md) and [OpenAPI tests](src/test/java/com/gdsc/boilerplate/springboot/integration/OpenApiIT.java).
  Test permissions and error responses.
- For a schema change, add a [Liquibase changeset](src/main/resources/db/changelog/sql).
  Include it in the [master changelog](src/main/resources/db/changelog/db.changelog-master.yaml).
- If other modules need access, publish interfaces and results in `application/api`.
  Mark that package with `@NamedInterface("api")` in `package-info.java`.
  Run the [module boundary tests](docs/testing.md#module-boundaries).

If you rename the base package, update `applicationPackage` in [Gradle](build.gradle.kts).
Check package names in queries, tests, Spring settings and the [SpotBugs filter](gradle/spotbugs-exclude.xml).

## Build and test

Use JDK 25. Spotless needs npm for YAML. CI uses Node.js 24.
Integration tests start PostgreSQL containers with Docker.

| Command | Purpose |
| --- | --- |
| `./gradlew bootJar` | Build `build/libs/spring-boot-boilerplate.jar`. |
| `./gradlew spotlessApply` | Format source files and configuration. |
| `./gradlew spotlessCheck` | Check the format without edits. |
| `./gradlew check -x test --continue` | Compile and analyze application and test code without Docker. |
| `./gradlew test --tests '*ArchitectureTest'` | Check module boundaries with ArchUnit and Spring Modulith. |
| `./gradlew check bootJar` | Run all Gradle checks and tests. Build the JAR. |

To run the JAR, follow the [local development steps](#local-development).
Replace the last command with `java -jar build/libs/spring-boot-boilerplate.jar`.

### Formatting and code quality

[VS Code](.vscode/settings.json) and Spotless use the same [Java format](gradle/eclipse-formatter.xml).
Keep Java lines within 100 characters, except package and import statements.
Spotless skips Liquibase changesets to preserve their checksums.

Error Prone and NullAway check code at compile time. Use JSpecify `@Nullable` for values that can be null.
The `check` task also runs Checkstyle, PMD and SpotBugs.
[CI](.github/workflows/ci.yml) tests both Docker images with PostgreSQL and scans each image with Trivy.

See the [test reports](docs/testing.md#7-running-the-full-automated-suite) and [OpenRewrite recipes](docs/testing.md#8-refactoring-with-openrewrite).

## Configuration

### Required values

Compose requires four values. [`.env.example`](.env.example) supplies the database name and user.
**For a new installation, you only need to supply the two secrets.**

| Setting | Value in `.env.example` | Action |
| --- | --- | --- |
| `POSTGRES_PASSWORD` | Empty | [Generate a password](#prepare-the-environment) for the database. |
| `JWT_SECRET` | Empty | Use a separate random key of at least 32 UTF-8 bytes. Use the same key on all API instances. |
| `POSTGRES_DB` | `boilerplate` | Keep this value or specify your database name. |
| `POSTGRES_USER` | `postgres` | Keep this value or specify your database user. |

### Automatic configuration

[Compose](docker-compose.yml) connects the API to `db:5432`.
Change the tag in `services.db.image` to set the PostgreSQL version for both Compose and Testcontainers.
Outside Compose, the API uses `localhost` and `POSTGRES_HOST_PORT` by default.
At startup, Liquibase applies pending changesets. Hibernate then checks the database schema.

### Optional overrides

Use `.env` to change the defaults.
See [`application.yaml`](src/main/resources/application.yaml) for the Spring defaults.

| Setting | Default | Purpose |
| --- | --- | --- |
| `APP_HOST_PORT` | `8080` | API port on the Docker host |
| `POSTGRES_HOST_PORT` | `5432` | PostgreSQL port on the Docker host |
| `JWT_EXPIRATION_MINUTES` | `10` | Token lifetime in minutes |
| `DB_POOL_SIZE` | `10` | Maximum connections per API instance |
| `DB_CONNECTION_TIMEOUT_MS` | `30000` | Maximum wait for a connection in milliseconds |
| `DB_STATEMENT_TIMEOUT` | `15s` | Time limit per SQL statement |
| `DB_LOCK_TIMEOUT` | `3s` | Time limit per lock attempt |
| `APP_BUILD_TARGET` | `plain` | Use `aot` for the JVM ahead-of-time cache. |
| `COMPACT_HEADERS` | `false` | Use `true` for compact object headers. |
| `VIRTUAL_THREADS_ENABLED` | `true` | Use `false` for platform threads. |

- **Database** — Keep the lock timeout below the statement timeout. Both limits also apply to Liquibase.
  Keep `READ COMMITTED`. After the role lock, the API must see whether another administrator still exists.
- **Docker** — After changes to `APP_BUILD_TARGET` or `COMPACT_HEADERS`, run `docker compose up -d --build backend`.
  Use `APP_JVM_OPTIONS` for JVM options at runtime.
- **Browser access** — Set `CORS_ALLOWED_ORIGINS` to a comma-separated list of origins.
  The default profile permits only the same origin.
  The local profile also permits `http://localhost:3000` and `http://localhost:8080`.
  Specify each origin if you enable credentials.

The API never authenticates users with cookies.
Protected writes with cookies and no bearer header require a CSRF token.

## License

[Apache License 2.0](LICENSE)
