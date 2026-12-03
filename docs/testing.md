# Testing guide and templates

Choose the smallest test that can detect the failure you care about. Unit, integration and system describe the scope. Manual describes who performs the steps. A tester can run a system test manually, then automate the same scenario once the expected result is clear.

| Question about this API | Test to write | What runs |
| --- | --- | --- |
| Does the order service reject 999 VND before charging the customer? | Unit | The service, with test doubles for persistence and payments |
| Does registering an existing email return the documented conflict? | Integration | Spring MVC, the service and PostgreSQL through Testcontainers |
| Can a client register and log in to the packaged application? | System | The built backend and database, accessed through the published HTTP port |
| Can a developer see why a signed-out request to list users failed in Swagger UI? | Manual | A tester follows the steps in a browser and records observations |

## Test pyramid

| Layer | How to allocate cases | Example |
| --- | --- | --- |
| Unit — broad base | Cover business rules, input partitions and boundary values here. These cases run frequently and pinpoint a failing rule. | Exercise the payment amount at 999, 1,000, 50,000,000 and 50,000,001 VND. |
| Integration — narrower middle | Add cases where the result depends on components working together. Include failures the unit tests cannot reveal. | Check that a duplicate email stored in PostgreSQL produces the documented HTTP conflict. |
| System — narrow top | Keep a few critical journeys through the packaged application. Each case costs a deployment and a failure can have several causes. | Register through the published port and log in with that account. |

Allocate by risk and feedback time. A database constraint can justify several integration cases even when one system journey suffices. Manual checks can exercise any layer and are especially useful for exploratory work and user-visible behavior.

## F.I.R.S.T. principles

| Principle | Apply it when writing a test |
| --- | --- |
| Fast | Run a price or validation rule directly in JUnit. Start Spring and PostgreSQL when the behavior depends on them. |
| Independent | Create the member your case needs. Run the case on its own or after any other case and expect the same result. |
| Repeatable | Control time, input and external responses. A fixed expiry instant and a local payment stub make failures reproducible. |
| Self-validating | Encode the pass condition in assertions. CI can detect a wrong status or error code without someone reading logs. |
| Timely | Define the expected behavior while implementing the change. For a bug fix, first reproduce the failure with a regression test. |

## Naming convention

For new JUnit methods, use `operation_condition_expectedResult`. Read the three parts in order: what is being tested, under what condition, and what the caller should observe. Use the operation's Java name for a unit test and the client-facing action for an API case.

| Operation under test | Condition | Expected result | Test method |
| --- | --- | --- | --- |
| `decode64` | Input uses the URL-safe alphabet | Decoded text is returned | `decode64_urlSafeInput_returnsDecodedText` |
| `register` | The email is already registered | HTTP 409 is returned | `register_existingEmail_returnsConflict` |
| `createOrder` | Amount is below the minimum | No payment reaches the gateway | `createOrder_amountBelowMinimum_skipsGateway` |

Use the same three parts in plain language for a system or manual case title. A failure report should be understandable before anyone opens the test body.

## Arrange–Act–Assert (AAA)

1. **Arrange** the starting state. Create the inputs, construct the subject and configure any stub responses. In the duplicate-email case, the first successful registration is setup. Checking its 201 response tells you when setup itself failed.
2. **Act** once on the behavior named by the test. Submit the second registration and capture its response. For an exception, pass this single action to JUnit's `assertThrows`.
3. **Assert** the observable result. Check the captured response for HTTP 409 and `EMAIL_ALREADY_EXISTS`. Both assertions describe the same rejection.

Separate the phases with blank lines. If a second action tests an independent rule, give it its own case and name. In a system journey, several actions can belong together when the result of one is a prerequisite for the next.

## Assertions and mocking

- Use an independently known expected value. In JUnit's `assertEquals(expected, actual)`, put the expected value first so a failure shows the difference correctly. With AssertJ, write `assertThat(actual).isEqualTo(expected)`.
- Assert what a caller or operator relies on. For a rejected request, check the status and stable error code. For a rejected payment, also check that no charge was submitted if that is part of the rule. Match exact prose only when the text is itself a requirement. [HTTP API contract](api-contract.md)
- For a failure path, assert the specific exception type and any meaningful error field. Let a missing exception fail the test. One behavior may need several assertions.
- Use real value objects and the real class under test. A **stub** supplies an input from a collaborator, such as a gateway timeout. A **mock** records calls so the test can verify a side effect. Mockito supports both roles.
- Stub only the calls needed for the scenario. Verify an interaction when the call itself matters: `verifyNoInteractions(gateway)` checks that an invalid amount never reached MoMo. Verify call count or order only when duplicate or out-of-order calls change the outcome.
- When checking a database constraint, run PostgreSQL. A mocked repository that always throws a configured exception can exercise service error handling, but cannot establish that the constraint works.

## Test data management

| Data need | Practice in this project |
| --- | --- |
| Boundary inputs | Fix values that drive the outcome. For the minimum amount, use exactly 999 and 1,000 VND. Use a parameterized test when each row exercises the same rule. |
| Unique identities | Generate an email per case when PostgreSQL enforces uniqueness. Reuse that exact email within a duplicate-registration case. Keep role, amount and other behavior-driving values explicit. |
| Shared setup | Extract a small builder or factory when setup repeats. Give it valid defaults and override the field that explains this case, such as the amount. |
| State and cleanup | Use a disposable database. With random-port HTTP tests, server writes run in their own transactions. Give each test its own records or clean them explicitly. Reset mutable gateway stubs between cases. |
| Time and sensitive data | Fix the clock for expiry boundaries where possible. Use synthetic accounts, keys and payment responses. Redact passwords and bearer tokens from failure reports and manual evidence. |

## Test code smells to avoid

| Smell | How it appears | What to change |
| --- | --- | --- |
| Mystery guest | Login passes only because another test created the account. | Create the member in the case or a clearly named fixture. |
| Eager test | One method tests invalid amounts, admin permissions and payment timeouts. | Split it by behavior so the failing name identifies the broken rule. |
| Weak assertion | A registration conflict test checks only that the response has a body. | Assert HTTP 409 and the specific error code. |
| Brittle mock expectations | Reordering harmless repository reads breaks a service test. | Assert the returned state and verify only meaningful side effects. |
| Flaky timing | A test sleeps for a second and assumes a request has finished. | Wait for the completion signal with a bounded timeout, or use a controlled clock. |
| Logic in the expected result | The test computes the expected signature by calling the signer under test. | Use a fixed, independently verified input/output pair. |

## Unit test template

Place the test under `src/test/java` in the package of the class it exercises. Use JUnit Jupiter and an assertion on the return value, exception or side effect. Construct the class directly. Use Mockito when a collaborator would otherwise perform I/O.

This method fits in `EncoderTest`. Replace the input and expected output for another encoding rule. The expected text comes from a known input/output pair, so a defect in the encoder cannot also generate the expected result.

```java
@Test
void decode64_urlSafeInput_returnsDecodedText() {
    // Arrange
    String encoded = "fn5-";

    // Act
    String decoded = Encoder.decode64(encoded);

    // Assert
    assertEquals("~~~", decoded);
}
```

Run the reference case with `./gradlew test --tests '*EncoderTest'`. For a service rule with a side effect, see how the order test checks that an invalid amount never reaches the repository or payment gateway. [EncoderTest](../src/test/java/com/gdsc/boilerplate/springboot/payment/momo/shared/utils/EncoderTest.java) · [OrderServiceMoMoFailureTest](../src/test/java/com/gdsc/boilerplate/springboot/service/OrderServiceMoMoFailureTest.java)

## Integration test template

Choose a real boundary that could break, such as a database constraint, HTTP serialization or the security filter chain. For the registration example, use the fixture in `AuthenticationIntegrationTest`: it starts Spring Boot on a random port, exposes a `RestTestClient` named `http`, and provisions PostgreSQL through Testcontainers. Docker must be running. The fixture supplies its own database and signing key.

The first request establishes the precondition. The second must receive the conflict documented for that same email.

```java
@Test
void register_existingEmail_returnsConflict() {
    // Arrange
    String email = java.util.UUID.randomUUID() + "@example.test";
    var registration = Map.of("email", email, "full_name", "Test Member",
            "password", "Example123", "confirm_password", "Example123");
    http.post().uri("/auth/register").body(registration)
            .exchange().expectStatus().isCreated();

    // Act
    var response = http.post().uri("/auth/register").body(registration).exchange();

    // Assert
    response.expectStatus().isEqualTo(409);
    response.expectBody().jsonPath("$.error.code").isEqualTo("EMAIL_ALREADY_EXISTS");
}
```

Run the reference fixture with `./gradlew test --tests '*AuthenticationIntegrationTest'`. For an integration that crosses an outbound HTTP boundary, the MoMo suite uses a local gateway stub and checks the order state in PostgreSQL. [AuthenticationIntegrationTest](../src/test/java/com/gdsc/boilerplate/springboot/AuthenticationIntegrationTest.java) · [MoMoHttpPostgresEndToEndTest](../src/test/java/com/gdsc/boilerplate/springboot/MoMoHttpPostgresEndToEndTest.java)

## System test template

Record the build under test, deployment settings, client entry point, user journey and expected results. Use the same public interface a client uses. This checks packaging, configuration and service communication as well as application behavior.

**Log in with a newly registered account and receive a bearer token.** Start the Compose stack with a disposable database using the [setup instructions](../README.md#configuration). Wait for `/actuator/health` to return `UP`. The check below uses Bash, curl, jq and OpenSSL. Set `API_BASE_URL` if the published port differs from 8080.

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

A zero exit status means both requests met their expectations. Each run creates one member in the disposable database. When adapting the case, replace the requests, expected status codes and body assertions together.

## Manual test template

Copy this record into an issue or test report. Fill in the expected results before execution. Record the actual result for each step so another tester can reproduce a failure.

| Field | Fill in |
| --- | --- |
| Case and requirement | Operation, condition and expected result, plus the requirement being checked |
| Build and environment | Commit or image tag, base URL, relevant flags, browser or client |
| Preconditions and data | Starting state, user role and disposable fixtures |
| Steps | Numbered actions, each with an expected and an actual result |
| Outcome and evidence | Pass, fail or blocked, with a redacted response or screenshot and an issue link for failures |
| Cleanup | Data or configuration to restore |

**List users without a bearer token and see HTTP 401 in Swagger UI.** Use a disposable deployment with `SWAGGER_ENABLED=true` and a healthy database. Start in a private browser window with no bearer token. Record your observation in the last column.

| Step | Expected | Actual |
| --- | --- | --- |
| 1. Open `/api-docs` in the browser. | Swagger UI loads and displays the API operations. | |
| 2. Expand `GET /users`. Select **Try it out**, keep the default pagination and select **Execute**. | The response panel shows HTTP 401 and `error.code` equals `UNAUTHORIZED`. | |

This case creates no user data. If you enabled Swagger for the check, restore the original flag and recreate the backend.

## Running the automated suite

From the project root, run `./gradlew test` with Java 25 and Docker available. Open `build/reports/tests/test/index.html` for failures and assertion details. The Gradle task runs the Java test suite. Run the deployed system check separately against the image you intend to release.
