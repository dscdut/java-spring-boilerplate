# HTTP API contract guide and template

Use this guide when adding an endpoint or changing behavior that a client depends on. A contract should let a client developer construct a valid request, recognize success and decide what to do after a failure.

## Write an endpoint contract

1. Identify the caller and the action. Give the HTTP method and exact path, the required authority, and any ownership or feature-flag restrictions.
2. Describe inputs using their names on the wire. Distinguish path parameters, query parameters, headers and JSON fields. Record types, required values, defaults, units and bounds wherever they affect the request.
3. Show a realistic request and the corresponding success response. Include the status, meaningful headers and exact JSON shape. For HTTP 204, specify an empty body.
4. List the failures a client can act on. Pair each condition with its HTTP status, stable error code and recovery action. For writes, explain what may already have happened if the response is lost and whether repeating the request can duplicate the action.
5. Verify the examples against the HTTP endpoint. Check the generated schema at `/v3/api-docs` with Swagger enabled. When a change renames a field, tightens validation or changes a response shape, document the impact on existing callers. [Testing guide](testing.md)

## Copyable endpoint template

Copy this block into your feature's API documentation. Replace the placeholders and omit rows or sections that do not apply.

````markdown
### <METHOD> <path> — <client action>

<What the caller can accomplish and what changes on the server.>

**Access** — <Public or bearer token, required authority, ownership, feature flag>

| Input | Location | Type | Required | Rules or default |
| --- | --- | --- | --- | --- |
| <wire name> | <path, query, header or JSON body> | <type> | <yes/no> | <constraint, unit or default> |

**Request**
```http
<METHOD> <path with example parameters> HTTP/1.1
<headers>

<example body, if any>
```

**Success** — <HTTP status, relevant headers, response fields and optionality>
```json
<example JSON, or replace this block with “Empty body” for HTTP 204>
```

| Failure condition | HTTP status | error.code | Client action |
| --- | --- | --- | --- |
| <condition> | <status> | <code> | <how to recover> |

**Repeat requests** — <side effects, duplicate handling and recovery after a timeout>
**Verification** — <test or reproducible request that checks this contract>
````

## Worked example — register a member

### POST /auth/register

Creates a member account. The route is public. Send `Content-Type: application/json` with these four required string fields.

| JSON field | Rule |
| --- | --- |
| `full_name` | Up to 255 characters. ASCII letters, optionally separated by individual spaces, apostrophes or hyphens. |
| `email` | A unique address up to 255 characters. No leading, trailing or consecutive dots in the local part. Domain labels contain 1–63 ASCII letters, digits or internal hyphens. The last label has 2–63 letters. |
| `password` | 7–50 characters, including an uppercase ASCII letter and a digit. The UTF-8 encoding must fit in 72 bytes. A longer encoding produces the field error `password / INVALID_LENGTH`. |
| `confirm_password` | Must match `password`. |

**Request**

```http
POST /auth/register HTTP/1.1
Content-Type: application/json

{"full_name":"Jane Doe","email":"jane@example.test","password":"Example123","confirm_password":"Example123"}
```

**Success** — HTTP 201 with the assigned numeric ID, email and full name. To obtain a token, call `POST /auth/login`.

```json
{"data":{"id":42,"email":"jane@example.test","full_name":"Jane Doe"}}
```

| Failure condition | Status | error.code | Client action |
| --- | --- | --- | --- |
| The request body contains malformed JSON | 400 | `INVALID_REQUEST` | Correct the JSON and resubmit. |
| A field fails validation | 400 | `VALIDATION_FAILED` | Use `error.fields` to identify the inputs to correct. |
| The email is already registered | 409 | `EMAIL_ALREADY_EXISTS` | Offer login for the existing account or accept a different email. |

If the first request succeeded but its response was lost, sending the same registration again returns 409. The client can try logging in with the original credentials. A mismatched password confirmation produces this field-level response when the other inputs are valid.

```json
{"error":{"code":"VALIDATION_FAILED","message":"Request validation failed","fields":[{"field":"confirm_password","code":"MISMATCH"}]}}
```

Verify by registering a fresh email, checking the 201 response and submitting the same request again to check the 409 and its error code. [Authentication integration tests](../src/test/java/com/gdsc/boilerplate/springboot/integration/AuthenticationIT.java)

## Current route reference

Application endpoints return JSON under `data` except for HEAD and empty 204 responses. Protected routes accept `Authorization: Bearer <token>`. Actuator health, OpenAPI and Swagger UI keep their own response formats.

| Request | Access | Success | Contents of `data` |
| --- | --- | --- | --- |
| `POST /auth/register` | Public | 201 | `id`, `email`, `full_name` |
| `POST /auth/login` | Public | 200 | `token` |
| `GET /users` | ADMIN | 200 | `total`, `items` (array of users) |
| `HEAD /users` | ADMIN | 200 | Empty body |
| `PUT /users` | MEMBER, own profile | 200 | Updated user |
| `PUT /admin/users/{id}` | ADMIN | 200 | Updated user |
| `DELETE /admin/users/{id}` | ADMIN | 204 | Empty body |

JSON type mismatches return 400 `INVALID_REQUEST`. Send strings for text fields
and a JSON integer for `role_id` on `PUT /admin/users/{id}`. Quoted numbers and
decimals are rejected before updating the account. Clients that relied on
automatic conversions must send the declared types.

A user contains `id`, `full_name`, `email` and a `role` object with `id` and `name`. `GET /users` accepts positive integer query parameters `page` (one-based, default 1) and `page_size` (default 10). The maximum page size defaults to 100 and can be set with `APP_PAGINATION_MAX_PAGE_SIZE`. A larger request returns HTTP 400 with the field error `page_size / OUT_OF_RANGE`. The offset `(page - 1) * page_size` must fit the JPA limit of 2,147,483,647. A larger offset returns HTTP 400 with `page / OUT_OF_RANGE`. An empty collection returns `{"data":{"total":0,"items":[]}}`.

`GET /users` returns accounts in ascending `id` order. Inserts and deletions between requests can change which accounts fall on a page.

Registration and both update endpoints apply the name and email format rules above. They accept up to 255 characters in `full_name` and `email`. A longer value returns HTTP 400 with `VALIDATION_FAILED` and the field code `INVALID_LENGTH`.

`PUT /users` updates the authenticated member's `full_name` and `email`. The bearer token identifies the account by its ID, including after an email change. A successful update returns the current profile under `data`. An email owned by another account returns HTTP 409 with `EMAIL_ALREADY_EXISTS`.

Login attempts with a password longer than 72 UTF-8 bytes return the same HTTP 401 as other invalid credentials. An internal failure while retrieving credentials returns HTTP 500 with `INTERNAL_SERVER_ERROR`. Clients can retry after service recovery.

Both update endpoints return HTTP 409 with `ACCOUNT_WRITE_CONFLICT` if a competing transaction changes a field this request is writing, or deletes the account after it was loaded. The losing request is rolled back in full. Refresh the account and reconcile the intended edits before resubmitting. Transactions changing separate fields, such as a name and a role, can both commit. Conflict detection begins when the service loads the account in the current request.

`DELETE /admin/users/{id}` checks the role while holding a row lock. If promotion commits first, deletion returns 403 and the admin account is preserved. If deletion commits first, a promotion that already loaded the account returns 409. A subsequent update to the missing account returns 404.

**Compatibility with earlier clients.** Clients that previously read a bare user or token now read it under `data`. In particular, the login token is at `data.token`, and the former user-list fields `total` and `data` are now `data.total` and `data.items`. Error handling uses the symbolic `error.code` in place of the former numeric `error_code`.

Sign-out is client-side. Discard the token. The API has no logout endpoint
or browser redirect. Existing tokens expire at their signed expiry time.
HEAD responses have no JSON body, including on error.

## Errors

Use `error.code` for program decisions and `error.message` for a human-readable explanation. For field validation, each entry in `error.fields` identifies a wire field and its constraint code, such as `email` and `INVALID_FORMAT`.

| Status | Common error codes | Meaning |
| --- | --- | --- |
| 400 | `INVALID_REQUEST`, `VALIDATION_FAILED` | The request cannot be parsed or an input violates a rule. |
| 401 | `UNAUTHORIZED` | Login failed, or credentials for a protected route are missing or invalid. |
| 403 | `FORBIDDEN` | The caller lacks permission for the action. |
| 404 | `NOT_FOUND` | The resource is absent. |
| 405 / 415 | `METHOD_NOT_ALLOWED` / `UNSUPPORTED_MEDIA_TYPE` | The method or request media type is unsupported. |
| 409 | `EMAIL_ALREADY_EXISTS` | The requested email is already in use. |
| 409 | `ACCOUNT_WRITE_CONFLICT` | A concurrent write conflicted with this update. |
| 500 | `INTERNAL_SERVER_ERROR` | An unexpected application error occurred. |
