# Testing Guide and Templates

> **Summary:** Pick the smallest test that can catch the failure you care about. `Unit`, `Integration`, and `System` define which application layers run. `Manual` defines who executes the steps. Once a manual system scenario has clear expected results, automate it as a system test.

---

## 1. Test pyramid: choosing the right scope

The **test pyramid** balances fast feedback against production realism. Lower-layer tests run quickly and isolate exact bugs. Higher-layer tests run slower because they start real infrastructure.

| Question about the API | Test type | What runs |
| --- | --- | --- |
| Does registration reject a 6-character password? | **Unit** | Jakarta Validation and the registration DTO only |
| Does a duplicate email return HTTP `409`? | **Integration** | Spring MVC, service layer, and PostgreSQL via Testcontainers |
| Can a client register and log in to the packaged app? | **System** | The built backend container and database over HTTP |
| Can a developer see why a signed-out request failed in Swagger UI? | **Manual** | A tester runs the steps in a browser and records results |

### How to allocate test cases

| Layer | Allocation rule | Example |
| --- | --- | --- |
| **Unit** *(broad base)* | Cover business rules, input partitions, and boundary values. Run these on every change to pinpoint broken logic fast. | Test passwords of `6`, `7`, `50`, and `51` characters. |
| **Integration** *(narrower middle)* | Test behaviors that depend on real wiring (SQL constraints, JSON serialization, security filters) that unit tests cannot prove. | Verify that a PostgreSQL unique constraint produces HTTP `409`. |
| **System** *(narrow top)* | Keep a few end-to-end journeys against the packaged app. Each case costs a deployment and failures can have several causes. | Register on the published HTTP port and log in with that user. |

Allocate effort by **risk** and **feedback time**. A database constraint can justify several integration tests even when one system journey is enough. Manual checks work at any layer, especially for exploratory testing and visual UI behavior.

---

## 2. F.I.R.S.T. principles

| Principle | Role in test quality | How to apply it in this project |
| --- | --- | --- |
| **F**ast | Keeps local runs and CI loops quick. | Run validation rules in plain JUnit. Start Spring and PostgreSQL only when behavior requires them. |
| **I**ndependent | Prevents cascading failures across tests. | Create the member your test needs inside that test. Expect the same result in any execution order. |
| **R**epeatable | Guarantees identical pass/fail results everywhere. | Control clocks, inputs, and external calls. Fix the expiry `Instant` or `Clock` in JWT token tests. |
| **S**elf-validating | Lets CI decide pass or fail without manual log inspection. | Encode every expected status code and `error.code` inside assertions. |
| **T**imely | Locks in expected behavior as code changes. | Write tests alongside new features. For bug fixes, write a failing regression test before fixing the bug. |

---

## 3. Naming convention and Arrange–Act–Assert (AAA)

### Naming convention: `operation_condition_expectedResult`

Read the three parts in order: **what is tested _ under what condition _ what the caller observes**. This lets any engineer read a CI failure report and identify the broken rule without opening the test file.

- For **unit tests**, use the Java method name as `operation`.
- For **API tests**, use the client-facing action.
- For **system and manual tests**, use plain language with the same three parts.

| Operation | Condition | Expected result | Test method name |
| --- | --- | --- | --- |
| `validate` | Password is too short | Reports a password violation | `validate_shortPassword_reportsViolation` |
| `register` | Email is already registered | Returns HTTP `409` | `register_existingEmail_returnsConflict` |

### Arrange–Act–Assert (AAA)

Separate the three phases with blank lines. If a second action tests an independent rule, move it to its own test method. System journeys may chain actions when one output is the input for the next.

1. **Arrange:** Build inputs, construct the subject, and configure stubs. In the duplicate-email integration test, the first `POST /auth/register` call is setup. Asserting its `201` status confirms setup succeeded.
2. **Act:** Execute the single behavior under test and capture its result. For expected exceptions, wrap this single call in JUnit's `assertThrows`.
3. **Assert:** Check all observable outputs (for example, HTTP `409` and `EMAIL_ALREADY_EXISTS`).

---

## 4. Assertions, stub vs. mock, and test data

### Assertion rules
- **Use an independent expected value.** In JUnit `assertEquals(expected, actual)`, put `expected` first so diff messages read correctly. In AssertJ, write `assertThat(actual).isEqualTo(expected)`.
- **Assert contract fields, not arbitrary prose.** For rejected requests, assert the HTTP status and stable `error.code` ([API contract](api-contract.md)). Match `error.message` text only when the exact wording is a requirement.
- **Check failure paths thoroughly.** Assert the exact exception class and meaningful fields. Let a missing exception fail the test.

### Stub vs. Mock (Mockito)
- A **stub** supplies canned return values from a collaborator (such as a repository lookup) so the class under test can run.
- A **mock** records method calls so the test can verify a required side effect.
- **Keep mocks minimal:** Use real value objects and the real class under test. Stub only what the scenario calls. Verify call counts or order only when duplicate or out-of-order calls alter the outcome.
- **Use real PostgreSQL for DB constraints:** A mocked repository that throws an exception tests error mapping, not whether the database constraint actually triggers.

### Test data management

| Data need | Project practice |
| --- | --- |
| **Boundary values** | Pin the exact thresholds (for min length `7`, test `6` and `7`). Use parameterized tests when rows share one rule. |
| **Unique identities** | Generate a random UUID email per test when PostgreSQL enforces uniqueness. Reuse that same email within duplicate-email cases. Keep roles explicit. |
| **Shared setup** | Extract a small builder or factory with valid defaults, then override only the field that explains the test case. |
| **State and cleanup** | Use a disposable database. Random-port HTTP tests run server writes in separate transactions, so each test must own its records or clean them up. |
| **Time and secrets** | Fix the `Clock` for expiry boundaries. Use synthetic users and signing keys. Redact passwords and tokens from reports and screenshots. |

---

## 5. Six test code smells to avoid

| Smell | How it looks | Fix |
| --- | --- | --- |
| **Mystery guest** | Login passes only because an earlier test created the user. | Create the user inside the test or an explicit fixture. |
| **Eager test** | One test method checks invalid passwords, admin permissions, and pagination. | Split into one test per behavior so the name pinpoints the failure. |
| **Weak assertion** | A conflict test checks only that the response body is non-empty. | Assert HTTP `409` and the exact `error.code`. |
| **Brittle mock** | Reordering harmless repository reads breaks a service test. | Assert returned state and verify only essential side effects. |
| **Flaky timing** | A test calls `Thread.sleep(1000)` and assumes work finished. | Wait for a completion signal with a bounded timeout, or inject a controlled clock. |
| **Logic in expected result** | The test calls the signer under test to compute the expected signature. | Compare against a fixed, independently verified input/output pair. |

---

## 6. Templates by test layer

### Unit test template

Place the file under `src/test/java` in the same package as the target class. Construct the class directly, use JUnit Jupiter and AssertJ, and mock only I/O collaborators.

```java
@Test
void validate_shortPassword_reportsViolation() {
    var request = new RegistrationRequest("Test Member", "member@example.test", "Short1", "Short1");
    try (var factory = Validation.buildDefaultValidatorFactory()) {
        var violations = factory.getValidator().validate(request);
        assertThat(violations).extracting(v -> v.getPropertyPath().toString())
                .containsExactly("password");
    }
}
```

### Integration test template

Target real integration boundaries such as database constraints, HTTP serialization, or the security filter chain. [AuthenticationIT](../src/test/java/com/gdsc/boilerplate/springboot/integration/AuthenticationIT.java) starts Spring Boot on a random port, exposes a `RestTestClient` named `http`, and provisions PostgreSQL via Testcontainers (Docker required).

```java
@Test
void register_existingEmail_returnsConflict() {
    // Arrange
    String email = java.util.UUID.randomUUID() + "@example.test";
    var registration = AccountRequests.registration(email, "Test Member", "Example123");
    http.post().uri("/auth/register").body(registration)
        .exchange().expectStatus().isCreated();

    // Act
    var response = http.post().uri("/auth/register").body(registration).exchange();

    // Assert
    response.expectStatus().isEqualTo(409);
    response.expectBody().jsonPath("$.error.code").isEqualTo("EMAIL_ALREADY_EXISTS");
}
```

[AccountRequests](../src/test/java/com/gdsc/boilerplate/springboot/integration/AccountRequests.java)
builds registration and login payloads and reads successful responses.
For a malformed request, show the invalid field directly in the test.
Run this fixture with `./gradlew test --tests '*AuthenticationIT'`.

### System test template

Record the build tag, deployment flags, entry point, user journey, and expected outputs. Call the same public interface that real clients use so packaging, configuration, and networking are verified together.

**Journey: Register a new member and log in for a bearer token.** Start the Compose stack with a disposable database ([Docker setup](../README.md#deploy-with-docker)), wait for `/actuator/health` to report `UP`, and run this script (requires `bash`, `curl`, `jq`, and `openssl`. Set `API_BASE_URL` if not `8080`):

```bash
(
  set -euo pipefail
  api="${API_BASE_URL:-http://127.0.0.1:8080}"
  email="system-$(openssl rand -hex 8)@example.test"
  body=$(mktemp)
  trap 'rm -f "$body"' EXIT

  registration=$(jq -n --arg email "$email" '{email: $email, full_name: "System Test", password: "Example123", confirm_password: "Example123"}')
  status=$(curl -sS -o "$body" -w '%{http_code}' --json "$registration" "$api/auth/register")
  test "$status" = 201
  jq -e --arg email "$email" '.data.email == $email' "$body" >/dev/null

  login=$(jq -n --arg email "$email" '{email: $email, password: "Example123"}')
  status=$(curl -sS -o "$body" -w '%{http_code}' --json "$login" "$api/auth/login")
  test "$status" = 200
  jq -e '.data.token | strings | length > 0' "$body" >/dev/null
)
```

Exit code `0` confirms both calls passed. Each run inserts one member into the disposable database.

### Manual test template

Copy this table into an issue or test report. Fill in **Expected** results before running, and record **Actual** results at each step so another tester can reproduce failures.

| Field | What to record |
| --- | --- |
| **Case and requirement** | Title using `operation_condition_expectedResult` plus requirement link |
| **Build and environment** | Commit or image tag, base URL, active flags, browser or HTTP client |
| **Preconditions and data** | Initial state, user role, and disposable test accounts |
| **Steps** | Numbered actions with expected and actual outcomes per step |
| **Outcome and evidence** | Pass, fail, or blocked, redacted response or screenshot, and issue link on failure |
| **Cleanup** | Accounts or flags to restore after testing |

**Example: List users without a bearer token and verify HTTP `401` in Swagger UI.** Use a disposable deployment with `SWAGGER_ENABLED=true` and a healthy database. Open a private browser window with no stored token.

| Step | Expected | Actual |
| --- | --- | --- |
| 1. Open `/api-docs` in the browser. | Swagger UI loads and lists the API operations. | |
| 2. Expand `GET /users`, select **Try it out**, keep default pagination, and select **Execute**. | The response shows HTTP `401` and `error.code` equals `UNAUTHORIZED`. | |

This check creates no data. If you enabled Swagger only for testing, restore the original flag and recreate the backend container.

---

## 7. Running the full automated suite

Use JDK 25, npm and a running Docker daemon. From the repository root, run

```sh
./gradlew check bootJar
```

For a faster check without Docker, run `./gradlew check -x test --continue`.
This runs the same formatting and static analysis tasks as the CI lint job.
It compiles both source sets and reports all failing checks in one run.
Error Prone and NullAway report diagnostics directly in the compiler output.
For fast feedback on both source sets, use `./gradlew compileTestJava`.

| Check | HTML report under `build/reports/` |
| --- | --- |
| Checkstyle | `checkstyle/main.html` and `checkstyle/test.html` |
| PMD | `pmd/main.html` and `pmd/test.html` |
| SpotBugs | `spotbugs/main.html` and `spotbugs/test.html` |
| JUnit, including integration tests | `tests/test/index.html` |

CI keeps failed lint reports in `static-analysis-reports` for seven days.
To investigate one finding, run its task directly, such as `./gradlew spotbugsTest`.
SpotBugs uses maximum analysis effort and blocks medium- and high-confidence findings.
Keep exceptions local to the affected rule and code, as in the
[JPA association filter](../gradle/spotbugs-exclude.xml).

### Module boundaries

Run `./gradlew test --tests '*ArchitectureTest'` without Docker. ArchUnit checks
layer dependencies, cycles and placement of feature classes ending in `Service`.
Spring Modulith checks each business module's published interfaces. The
`shared` package exposes technical types and ArchUnit checks the wiring in
`bootstrap` separately. Open `build/spring-modulith-docs/components.puml` in a
PlantUML viewer or download the `module-diagram` artifact from CI.

### Containers and dependencies

[CI](../.github/workflows/ci.yml) starts each Docker target with a fresh PostgreSQL database.
The smoke test checks `/actuator/health` without creating application accounts.
The [integration tests](../src/test/java/com/gdsc/boilerplate/springboot/integration)
cover registration, login, access rules and cursor pagination.

The `plain` image must omit `app.aot`. The `aot` job requires the JVM to load
the cache and checks its filename in the startup log. With no cache path,
[`-XX:AOTMode=on`](https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html)
can load the JDK's default archive instead.

Trivy scans the exact image that passed the smoke test. A high or critical
finding in either Alpine packages or Java libraries fails that job. To check
an existing local image, run

```sh
trivy image --scanners vuln --severity HIGH,CRITICAL --exit-code 1 app
```

On pushes, the build records resolved Gradle dependencies. A separate job
submits the graph to GitHub without checking out or running project code.
For a new repository, enable Dependabot alerts and security updates, secret
scanning, push protection and CodeQL default setup for Java and GitHub Actions.
Branch protection and these GitHub settings belong to the repository.

### Persistence and concurrency

Run `./gradlew test --tests '*AccountPersistenceIT'` after a query change.
The test sends HTTP requests against a separate PostgreSQL database.
It counts Hibernate statements and HikariCP checkouts, including JWT authorization.
Keep these requests sequential because the counters cover the whole application context.
The [query tests](../src/test/java/com/gdsc/boilerplate/springboot/integration/AccountPersistenceIT.java)
check that fetching more accounts on a page does not add a query for each row.

Run `./gradlew test --tests '*ProfileConcurrencyIT'` after changing write transactions.
The suite uses a disposable database and five connections for the lock holder,
three writers and the observer. It holds the admin role lock past the two-second
test timeout to check `503 ACCOUNT_LOCK_UNAVAILABLE`. A separate race checks
`409 LAST_ADMIN_REQUIRED` after the lock is released. Both verify the stored
name, email and role after the failed demotion.

## 8. Refactoring with OpenRewrite

OpenRewrite runs on demand. Its default recipe removes unused Java imports.
Start with a clean worktree, preview the patch, then apply and verify it.

```sh
./gradlew rewriteDryRun
# Review build/reports/rewrite/rewrite.patch if changes were found.
./gradlew rewriteRun
./gradlew spotlessApply check bootJar
```

Use `./gradlew rewriteDiscover` to find Java and Spring migration recipes.
To preview a different recipe, pass `-Drewrite.activeRecipe=<recipe-name>`
to `rewriteDryRun`. Use the same option with `rewriteRun` after review.
