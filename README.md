# Spring Boot Boilerplate

<p align="center">
  <a href="https://spring.io/projects/spring-boot"><img src="https://github.com/dscdut/java-spring-boilerplate/assets/92385045/2a8bc7c9-207b-4cbd-bba2-43151730731e" width="400" alt="Spring Boot Logo" /></a>
</p>

This starter uses Java 25, Spring Boot 4.2.1 and PostgreSQL 16. The account
module shows how to register users, sign in with JWT, update a profile and
manage roles. See [Gradle](build.gradle.kts) for dependency versions.

[API contract](docs/api-contract.md) · [Testing guide](docs/testing.md) · [Project structure](#project-structure)

## Deploy with Docker

Use Docker with Compose. The [Dockerfile](Dockerfile) builds the application with
the included Gradle wrapper. Local Gradle builds use JDK 25.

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

For a fresh installation, create a local environment file.

```sh
test -f .env || cp .env.example .env
```

Set `POSTGRES_PASSWORD` and `JWT_SECRET` in `.env`. Generate a separate secret for
each with `openssl rand -hex 32`. Reuse the database credentials for an existing volume.
Then start the API and check its health.

```sh
docker compose up -d --build
curl -fsS --retry 30 --retry-all-errors --retry-delay 2 --max-time 3 http://127.0.0.1:8080/actuator/health
```

The default ports are `8080` for the API and `5432` for PostgreSQL, both on loopback.
See [`.env.example`](.env.example) to change them. Run `docker compose down` to stop both services.

### Choose a Docker image

The default `plain` target runs the executable JAR. The optional `aot` target
uses the same application and a [JVM AOT cache](https://docs.spring.io/spring-boot/reference/packaging/aot-cache.html)
to shorten startup. Both use Java 25 and virtual threads by default.

```sh
docker build -t app .
docker build --target aot -t app:aot .
```

With Compose, set `APP_BUILD_TARGET=aot` in `.env` to opt in. Training uses the
runtime JRE with networking disabled and temporary credentials. The running
service still requires its own credentials, applies migrations and validates
the database schema.

To try compact object headers with either target, set `COMPACT_HEADERS=true`
in `.env` or pass `--build-arg COMPACT_HEADERS=true` to `docker build`.
Rebuild with `docker compose up -d --build backend` after changing either setting.
Use the build setting for AOT so cache training and startup use the same object layout.

## Local development

Use JDK 25 and Docker. From the project root, load your trusted `.env` file,
start PostgreSQL and run the API with the local Spring profile. If the Compose
backend is running, stop it first with `docker compose stop backend`.

```sh
set -a
. ./.env
set +a
docker compose up -d --wait db
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

### Using Swagger

The [local profile](src/main/resources/application-local.yaml) enables
[Swagger UI](http://localhost:8080/api-docs) and the
[OpenAPI document](http://localhost:8080/v3/api-docs). Other profiles disable
both by default. Set `SWAGGER_ENABLED` to override the profile.

### Build and test

The full check needs JDK 25, Docker and npm for YAML formatting. CI uses Node 24.
Packaging with `./gradlew bootJar` only needs the JDK.

```sh
./gradlew check bootJar
```

Gradle checks [formatting and code quality](#formatting-and-code-quality), runs
JUnit tests including ArchUnit, Spring Modulith and PostgreSQL integration tests,
and builds the executable JAR. [CI](.github/workflows/ci.yml) starts both Docker
targets, verifies registration, admin access, login and pagination, then scans
each tested image with Trivy.
With the environment loaded and PostgreSQL running, start the packaged app with
`java -jar build/libs/spring-boot-boilerplate.jar`.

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
│       ├── persistence/  Spring Data repositories for users and roles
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

Web adapters call use-case interfaces. ArchUnit rejects direct dependencies
from web adapters to service implementations or repositories. Application services own transactions
and coordinate reads and writes. `UserRepository` and `RoleRepository` inherit
CRUD operations from `JpaRepository` and declare only custom queries.
IAM uses ports for authentication and token generation. Keep HTTP types
in the web adapter and persistence code in infrastructure. Domain entities
can use JPA annotations and must remain independent of adapters.

### Trace a registration

1. [RegistrationController](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/registration/RegistrationController.java) receives `POST /auth/register`, validates the request and returns the HTTP response.
2. [RegistrationService](src/main/java/com/gdsc/boilerplate/springboot/iam/application/service/RegistrationService.java) computes the BCrypt hash before opening the write transaction. The transaction covers the role lookup and insert. PostgreSQL enforces email uniqueness on insert, including concurrent registrations.
3. [User.register](src/main/java/com/gdsc/boilerplate/springboot/iam/domain/model/User.java) enforces the new account's role and password-hash rules.
4. The service calls `userRepository.save(user)` and returns an `AccountView`. If the insert violates `uk_users_email`, [AccountErrorHandler](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/error/AccountErrorHandler.java) returns HTTP `409 EMAIL_ALREADY_EXISTS`.

[UserTest](src/test/java/com/gdsc/boilerplate/springboot/iam/domain/model/UserTest.java) checks the domain rules. [AuthenticationIT](src/test/java/com/gdsc/boilerplate/springboot/integration/AuthenticationIT.java) exercises the HTTP contract against PostgreSQL. [ProfileConcurrencyIT](src/test/java/com/gdsc/boilerplate/springboot/integration/ProfileConcurrencyIT.java) checks competing writes against the same unique constraint.

### Add a use case to IAM

For example, to let an administrator list accounts by role, add a query parameter to [AccountListController](src/main/java/com/gdsc/boilerplate/springboot/iam/infrastructure/web/admin/AccountListController.java). Expose it on `AccountListUseCase`, implement it in `AccountListService`, and add the query method to `UserRepository` in `iam/infrastructure/persistence`. Keep request parameters and response mapping in the web package.

Both list routes fetch accounts and their roles in a single query.
`GET /users` includes an exact total and runs a count query when needed.
`GET /users/cursor` fetches up to one extra row to detect the next page
and skips the count. See the [pagination rules](docs/api-contract.md#4-current-route-reference-and-core-rules).

Cover filters and pagination in the HTTP integration tests. Check access rules,
cursor errors and the number of SQL statements together.

```sh
./gradlew test --tests '*AuthenticationIT' --tests '*SecurityPolicyIT' --tests '*AccountPersistenceIT'
```

For a new domain rule, put its unit test in the matching `iam/domain` test package.

### Adding a bounded context

1. Put a distinct capability next to `iam`. For example, a `payment` module can own a `payment/domain/model/Payment` and a `payment/application/service/RecordPaymentService`. Keep the transaction on the application service.
2. Put repositories in `payment/infrastructure/persistence` and HTTP endpoints and request DTOs in `payment/infrastructure/web`. Use `payment/application/port` for contracts such as an external payment gateway.
3. When another module needs payment status, publish the lookup interface and its result in `payment/application/api`. Mark that package with Spring Modulith's `@NamedInterface("api")` in `package-info.java`. Keep each module's entities, repositories and HTTP types internal.
4. For a schema change, add a new Liquibase changeset under `src/main/resources/db/changelog/sql`. Include it in [the master changelog](src/main/resources/db/changelog/db.changelog-master.yaml). Put domain tests in the matching `payment/domain` test package and HTTP/database tests in `integration`.
5. Run `./gradlew test --tests '*ArchitectureTest'` to check package placement and imports. [ArchitectureTest](src/test/java/com/gdsc/boilerplate/springboot/architecture/ArchitectureTest.java) discovers modules by their top-level package. Run `./gradlew check bootJar` to verify the application. See the [testing guide](docs/testing.md) and [API contract guide](docs/api-contract.md) for test and endpoint examples.

## Configuration

Spring MVC uses virtual threads by default. Set `VIRTUAL_THREADS_ENABLED=false`
to use platform threads. Compose passes `APP_JVM_OPTIONS` to the backend at runtime.
When upgrading, check both `.env` and the shell for older `CICompilerCount`,
`CompileThresholdScaling` and `-Xms` overrides. Clear `APP_JVM_OPTIONS` in `.env`
and unset any shell override to use JVM defaults. Keep existing credentials.

### Token Information

Set `JWT_SECRET` to a random key of at least 32 UTF-8 bytes and use the same key
on all instances. `JWT_MIN_SECRET_BYTES` can raise the minimum. Configure the issuer
with `JWT_ISSUER` and the lifetime with `JWT_EXPIRATION_MINUTES` (default 10).
Clients discard tokens on sign-out. The server checks the current role on every
protected request and rejects tokens for deleted accounts.

### Database Connection

Set database credentials and limits in [`.env`](.env.example) for Compose.
The [application configuration](src/main/resources/application.yaml) supplies the defaults.

| Setting | Default | Scope |
| --- | --- | --- |
| `DB_POOL_SIZE` | `10` | Maximum connections per backend instance |
| `DB_CONNECTION_TIMEOUT_MS` | `30000` | Maximum wait in milliseconds for a connection |
| `DB_STATEMENT_TIMEOUT` | `15s` | PostgreSQL time limit per statement |
| `DB_LOCK_TIMEOUT` | `3s` | PostgreSQL time limit per lock attempt |

Use PostgreSQL durations without spaces. These limits also apply to Liquibase.
Check the duration of migrations before deployment. Keep the lock limit below the statement limit.
Reserve connections for operations and other clients when you size the pool across replicas.

Login releases the connection before BCrypt verifies the password.
Virtual threads still hold a connection while a transaction uses it.
Use `READ COMMITTED` so a request that locks the admin role can see the
latest committed changes when it checks for another admin.

Only health is exposed by default. On a trusted network, set
`MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE=health,metrics` to let admins inspect
connection waits and pool usage before increasing the pool size.

### Security Configuration

Set anonymous routes in `security.public-post-paths` (POST only) and `security.public-paths` (all methods). The role checks on `/admin/**`, `/users/cursor`, `GET /users`, `HEAD /users` and `PUT /users` take priority. Roles use the seeded names `ADMIN` and `MEMBER`. Deployments that previously customized `APP_ROLE_ADMIN` or `APP_ROLE_MEMBER` should verify their stored role assignments before upgrading.

Send the JWT in the bearer header. The API never authenticates from cookies.
On protected writes, requests with cookies and no bearer header need a CSRF
token. An invalid bearer token still returns `401`.

Set `CORS_ALLOWED_ORIGINS` to the comma-separated origins of your browser clients. The default profile allows same-origin use. The local profile also allows `http://localhost:3000` and `http://localhost:8080`. Credentialed cross-origin requests require explicit origins. [Security settings](src/main/resources/application.yaml)

### Create the first admin or recover access

Liquibase creates the roles. Registration creates a member. No account has a default password.
Use the following procedure only with authorized access to the target database.

1. Register a new account under the control of the intended administrator.
2. Verify the owner and the exact ID and email from the registration response.
   A registered email alone does not prove ownership. Existing tokens receive new permissions immediately.
3. Set `ADMIN_ID` and `ADMIN_EMAIL` to those verified values in your shell.
4. Run the [grant script](scripts/grant-admin.sql) against the correct Compose project.

```sh
docker compose exec -T db sh -c \
  'psql -X -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v account_id="$1" -v email="$2"' \
  sh "${ADMIN_ID:?Set ADMIN_ID}" "${ADMIN_EMAIL:?Set ADMIN_EMAIL}" < scripts/grant-admin.sql
```

The script stops without a grant if the identifiers do not match one row.
Sign in with the new admin. Verify that `GET /users` returns HTTP 200.
For recovery, remove the old admin role after you verify the replacement.
The API rejects deletion of an admin and demotion of the last admin.

## Formatting and code quality

[EditorConfig](.editorconfig) sets four spaces for Java, Gradle and Dockerfile,
and two spaces for YAML. [Spotless](build.gradle.kts) uses the same
[Eclipse profile](gradle/eclipse-formatter.xml) for Java sources and tests.
VS Code uses this profile on save with the recommended Java extension.

- Keep Java lines within 100 characters, except package and import declarations.
  Spotless sorts static imports first, followed by regular imports.
- Keep short calls on one line. When wrapping a call or declaration, place each
  argument or parameter on a separate line. Align the closing parenthesis with
  the statement and keep a short `throws` clause on that line.
- Use blank lines between logical steps. In a multiline `catch`, align each
  `|` with the first exception type.

| Command | Effect |
| --- | --- |
| `./gradlew spotlessApply` | Format Java, Gradle Kotlin scripts and YAML, and normalize configuration whitespace. |
| `./gradlew spotlessCheck` | Check the same files without editing them. |
| `./gradlew check -x test --continue` | Compile and analyze application and test code without starting Docker. |

If Spotless reports `line-length`, wrap that Java line manually. ktfmt formats
Gradle scripts and Prettier formats YAML. Dockerfile, operational SQL scripts,
properties and XML files receive whitespace cleanup. Existing Liquibase SQL
changesets are excluded to preserve their checksums.

Error Prone and NullAway run during compilation of production and test code.
NullAway assumes non-null types under the application package. Use JSpecify
`@Nullable` for values that may be absent and check them before use. Keep
the `applicationPackage` setting in sync when renaming the starter.

[Checkstyle](gradle/checkstyle.xml) checks imports, naming and statement structure.
[PMD](gradle/pmd.xml) flags resource leaks, unsafe exception handling and complex
methods. SpotBugs analyzes compiled classes for defects such as possible null
dereferences and exposed mutable state. All three fail `check` on findings.
See the [testing guide](docs/testing.md#7-running-the-full-automated-suite) for
reports, architecture checks and on-demand OpenRewrite recipes.

## Optional examples

- `git switch example/momo` for the MoMo checkout flow.
- `git switch example/benchmark` for the load tests, measurement history,
  query sharing for concurrent readers and JVM tuning experiments.

## License

[Apache License 2.0](LICENSE)
