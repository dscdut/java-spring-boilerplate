# HTTP API Contract Guide and Template

> **Summary:** Use this guide when you add an endpoint or change behavior that a client relies on. An **API contract** defines the exact HTTP request and response rules between the server and client. It lets a client developer integrate without reading Java source code.

---

## 1. Role of an API contract and how to write one

An API contract prevents breaking changes between the backend and frontend or mobile clients. When you add or update an endpoint, document these five parts:

1. **Identify the caller and the action.** State the HTTP method, exact path, required authority (`Public`, `MEMBER`, or `ADMIN`), ownership rules, and any feature flags.
2. **Describe inputs by their exact wire names.** Separate path parameters, query parameters, headers, and JSON body fields. List each type, required flag, default value, unit, and valid range.
3. **Show a realistic request and success response.** Include the HTTP status code, important headers, and exact JSON shape. If the response is HTTP `204 No Content`, specify an empty body.
4. **List actionable failures and retry behavior.** Pair each failure with its HTTP status, stable `error.code`, and client recovery step. For write endpoints (`POST`, `PUT`, `DELETE`), explain what server state may exist if the response times out, and whether retrying can duplicate data.
5. **Verify examples against the live endpoint.** Check the generated OpenAPI schema at `/v3/api-docs` when Swagger is enabled. If a change renames a field, tightens validation, or alters a response shape, document the impact on existing callers. See [Testing guide](testing.md).

---

## 2. Copyable endpoint template

Copy this block into your feature documentation. Replace each `<placeholder>` and remove sections that do not apply.

````markdown
### <METHOD> <path> — <client action>

<What the caller accomplishes and what server state changes.>

**Access** — <Public or bearer token, required authority, ownership, feature flag>

| Input | Location | Type | Required | Rules or default |
| --- | --- | --- | --- | --- |
| `<wire name>` | <path, query, header, or JSON body> | <type> | <yes/no> | <constraint, unit, or default> |

**Request**
```http
<METHOD> <path with example parameters> HTTP/1.1
<headers>

<example body, if any>
```

**Success** — <HTTP status, relevant headers, response fields, and optionality>
```json
<example JSON, or replace this block with "Empty body" for HTTP 204>
```

| Failure condition | HTTP status | `error.code` | Client action |
| --- | --- | --- | --- |
| <condition> | <status> | `<code>` | <how to recover> |

**Repeat requests** — <side effects, duplicate handling, and timeout recovery>
**Verification** — <test name or reproducible request that verifies this contract>
````

---

## 3. Worked example — Register a member

### `POST /auth/register`

Creates a new `MEMBER` account. This route is public. Send `Content-Type: application/json` with these four required string fields.

| JSON field | Validation rule |
| --- | --- |
| `full_name` | Maximum 255 UTF-16 code units. Unicode letters with optional combining marks, separated by single spaces, apostrophes (`'`), or hyphens (`-`). |
| `email` | Unique address, maximum 255 characters. The local part cannot have leading, trailing, or consecutive dots. Domain labels contain 1–63 ASCII letters, digits, or internal hyphens. The final label has 2–63 letters. |
| `password` | 7–50 characters, including at least one uppercase ASCII letter and one digit. **Byte limit:** The UTF-8 encoding must fit within 72 bytes because BCrypt processes at most 72 bytes. A longer encoding returns the field error `password / INVALID_LENGTH`. |
| `confirm_password` | Must match `password` exactly. |

**Request**

```http
POST /auth/register HTTP/1.1
Content-Type: application/json

{"full_name":"Jane Doe","email":"jane@example.test","password":"Example123","confirm_password":"Example123"}
```

**Success** — Returns HTTP `201 Created` with the assigned numeric `id`, `email`, and `full_name`. Registration does not issue a token. To get a bearer token, call `POST /auth/login`.

```json
{"data":{"id":42,"email":"jane@example.test","full_name":"Jane Doe"}}
```

| Failure condition | Status | `error.code` | Client action |
| --- | --- | --- | --- |
| The request body has malformed JSON | 400 | `INVALID_REQUEST` | Fix the JSON syntax and resubmit. |
| One or more fields fail validation | 400 | `VALIDATION_FAILED` | Read `error.fields` to highlight the invalid inputs. |
| The email is already registered | 409 | `EMAIL_ALREADY_EXISTS` | Prompt the user to log in or enter a different email. |
| The write could not acquire a database lock | 503 | `ACCOUNT_LOCK_UNAVAILABLE` | Wait briefly before retrying. |

**Repeat requests (Retry / Timeout):** If the first request created the account on the server but its response was lost, sending the exact same request again returns `409 EMAIL_ALREADY_EXISTS`. The client can then try logging in with the submitted credentials.

If `confirm_password` does not match while all other fields are valid, the server returns this field-level error:

```json
{"error":{"code":"VALIDATION_FAILED","message":"Request validation failed","fields":[{"field":"confirm_password","code":"MISMATCH"}]}}
```

**Verification:** Register a fresh email and confirm HTTP `201`. Submit the exact same request again and confirm HTTP `409` with `EMAIL_ALREADY_EXISTS`. See [Authentication integration tests](../src/test/java/com/gdsc/boilerplate/springboot/integration/AuthenticationIT.java).

---

## 4. Current route reference and core rules

All application endpoints wrap JSON payloads inside a `data` object, except `HEAD` and empty `204` responses. Protected routes require the `Authorization: Bearer <token>` header. Actuator health, OpenAPI JSON, and Swagger UI keep their own response formats.

| Request | Access | Success status | Contents of `data` |
| --- | --- | --- | --- |
| `POST /auth/register` | Public | 201 | `id`, `email`, `full_name` |
| `POST /auth/login` | Public | 200 | `token` |
| `GET /users` | `ADMIN` | 200 | `total`, `items` (array of users) |
| `HEAD /users` | `ADMIN` | 200 | Empty body |
| `GET /users/cursor` | `ADMIN` | 200 | `items`, `next_after_id` (integer or null) |
| `HEAD /users/cursor` | `ADMIN` | 200 | Empty body |
| `PUT /users` | `MEMBER` (own profile) | 200 | Updated user |
| `PUT /admin/users/{id}` | `ADMIN` | 200 | Updated user |
| `DELETE /admin/users/{id}` | `ADMIN` | 204 | Empty body |

### Core protocol and concurrency rules

- **Strict JSON types:** Type mismatches return `400 INVALID_REQUEST`. Send JSON strings for text fields and a JSON integer for `role_id` on `PUT /admin/users/{id}`. The server rejects quoted numbers (such as `"1"`) and decimals (such as `1.0`) before updating the account.
- **Names:** Registration and both update routes accept Unicode letters and combining marks after letters. Use one space, ASCII apostrophe or hyphen between parts. The maximum length is 255 UTF-16 code units. The API preserves the supplied spelling, including decomposed accents.
- **User shape and pagination (`GET /users`):**
  - Each user object contains `id`, `full_name`, `email`, and a `role` object (`id`, `name`). An empty list returns `{"data":{"total":0,"items":[]}}`.
  - Query parameters are positive integers: `page` (one-based, default `1`) and `page_size` (default `10`). The default max page size is `100` (configured via `APP_PAGINATION_MAX_PAGE_SIZE`). A larger `page_size` returns `400` with `page_size / OUT_OF_RANGE`.
  - **Offset formula and limit:** The server computes $\text{offset} = (\text{page} - 1) \times \text{page\_size}$. This offset must not exceed the 32-bit JPA integer limit (`2,147,483,647`). Otherwise, the server returns `400` with `page / OUT_OF_RANGE`.
  - **Deterministic order:** Results sort by ascending `id`. Inserts or deletions between page requests can shift which accounts appear on a page.
- **Sequential reads (`GET /users/cursor`):**
  - Omit `after_id` for the first request. Use the same `page_size` limits as `GET /users`.
  - For example, send `GET /users/cursor?page_size=10`. If `data.next_after_id` is `42`, send `GET /users/cursor?after_id=42&page_size=10` next.
  - The server returns only IDs greater than the supplied positive integer, in ascending order. Gaps and deletion of the previous row do not invalidate the cursor.
  - Stop when `next_after_id` is `null`. An empty result is `{"data":{"items":[],"next_after_id":null}}`.
  - A non-numeric `after_id` returns `400 INVALID_REQUEST`. An out-of-range `after_id` or `page_size` returns `400 VALIDATION_FAILED` with the field code `OUT_OF_RANGE`.
  - This route omits the total. Each request sees its own database state. New rows can appear during the scan.
- **Profile updates (`PUT /users` and `PUT /admin/users/{id}`):**
  - Both endpoints enforce the same `full_name` and `email` format rules as registration. Longer values return `400 VALIDATION_FAILED` with field code `INVALID_LENGTH`.
  - `PUT /users` identifies the account by the user ID inside the bearer token, so it continues to work after an email change. If another account owns the new email, the server returns `409 EMAIL_ALREADY_EXISTS`.
  - Admin updates check a changed email before they check the role. A duplicate email takes priority over a missing role.
  - If a demotion would remove the last admin, the API returns `409 LAST_ADMIN_REQUIRED` and rolls back all fields. Promote another admin first.
- **Temporary lock contention (`503 ACCOUNT_LOCK_UNAVAILABLE`):**
  - Registration, profile updates, admin updates and deletion roll back if the write cannot acquire a required database lock. Wait briefly and recheck the account before retrying.
  - A demotion may time out before the service can check for another admin. Only a completed check can return `409 LAST_ADMIN_REQUIRED`.
- **Login (`POST /auth/login`) and sign-out:**
  - Passwords longer than 72 UTF-8 bytes return the same `401` status as other invalid credentials. This prevents leaking password length rules. An unexpected failure while reading credentials returns `500 INTERNAL_SERVER_ERROR`, and clients can retry after recovery.
  - **Sign-out is client-side:** Discard the stored token on the client. The API has no logout endpoint or browser redirect. Existing tokens remain valid until their signed expiration time (`exp`).
- **Concurrent write conflicts (`409 ACCOUNT_WRITE_CONFLICT`):**
  - Both update endpoints track changes from the moment the service loads the account. They use *dirty-field optimistic locking* to compare only modified columns against their original values.
  - If two concurrent transactions change **different fields** (for example, `full_name` and `role_id`), both commits succeed.
  - If a competing transaction changes the **same field** or deletes the account first, the losing transaction rolls back and returns `409 ACCOUNT_WRITE_CONFLICT`. Refresh the account and merge edits before retrying.
- **Delete vs. admin promotion (`DELETE /admin/users/{id}`):**
  - Deletion takes a database row lock before checking the target user's role:
    - If a promotion to `ADMIN` commits first, deletion returns `403` and preserves the admin account.
    - If deletion commits first, an in-flight update returns `409`, and any later update returns `404`.
  - A successful deletion removes the row permanently. Later requests with that account's token receive `401`.
- **Compatibility with older clients:**
  - Responses now wrap bare values under `data`. The login token is at `data.token`. User list fields `total` and `data` moved to `data.total` and `data.items`.
  - Error responses use symbolic `error.code` strings instead of numeric `error_code` values.
  - `HEAD` responses never include a JSON body, even on errors.

---

## 5. Standard error codes

Use `error.code` for programmatic handling and `error.message` for human-readable text. For validation errors, each object in `error.fields` identifies the wire `field` name and its constraint `code` (such as `email` and `INVALID_FORMAT`).

| HTTP status | Common `error.code` values | Meaning |
| --- | --- | --- |
| `400` | `INVALID_REQUEST`, `VALIDATION_FAILED` | Malformed JSON, wrong JSON type, or a field rule violation. |
| `401` | `UNAUTHORIZED` | Login failed, or a protected route lacks valid credentials. |
| `403` | `FORBIDDEN` | The caller is authenticated but lacks permission. |
| `404` | `NOT_FOUND` | The requested resource does not exist. |
| `405` / `415` | `METHOD_NOT_ALLOWED` / `UNSUPPORTED_MEDIA_TYPE` | The HTTP method or `Content-Type` header is not supported. |
| `409` | `EMAIL_ALREADY_EXISTS` | Another account already uses that email. |
| `409` | `ACCOUNT_WRITE_CONFLICT` | Another transaction modified or deleted the account first. |
| `409` | `LAST_ADMIN_REQUIRED` | At least one account must keep the ADMIN role. |
| `500` | `INTERNAL_SERVER_ERROR` | An unexpected server error occurred. |
| `503` | `ACCOUNT_LOCK_UNAVAILABLE` | An account write could not acquire a database lock. |
