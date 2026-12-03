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
| `full_name` | ASCII letters, optionally separated by individual spaces, apostrophes or hyphens. |
| `email` | A valid email in the accepted format. Each account has a unique email. |
| `password` | 7–50 characters, including an uppercase ASCII letter and a digit. |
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

Verify by registering a fresh email, checking the 201 response and submitting the same request again to check the 409 and its error code. [Authentication integration tests](../src/test/java/com/gdsc/boilerplate/springboot/AuthenticationIntegrationTest.java)

## Current route reference

Application endpoints return JSON under `data`, except for the empty 204 response. Protected routes accept `Authorization: Bearer <token>`. Actuator health, OpenAPI and Swagger UI keep their own response formats.

| Request | Access | Success | Contents of `data` |
| --- | --- | --- | --- |
| `POST /auth/register` | Public | 201 | `id`, `email`, `full_name` |
| `POST /auth/login` | Public | 200 | `token` |
| `GET /users` | ADMIN | 200 | `total`, `items` (array of users) |
| `PUT /users` | MEMBER, own profile | 200 | Updated user |
| `PUT /admin/users/{id}` | ADMIN | 200 | Updated user |
| `DELETE /admin/users/{id}` | ADMIN | 204 | Empty body |
| `POST /api/orders` | MEMBER, MoMo enabled | 200 | Created order |
| `GET /api/orders/payments/{orderId}/capture` | MEMBER, order owner, MoMo enabled | 200 | Saved order details |
| `PUT /api/orders/payments/{orderId}/capture` | MEMBER, order owner, MoMo enabled | 200 | `status` |

A user contains `id`, `full_name`, `email` and a `role` object with `id` and `name`. `GET /users` accepts positive integer query parameters `page` (one-based, default 1) and `page_size` (default 10). An empty collection returns `{"data":{"total":0,"items":[]}}`.

A created order can contain `order_id`, `payment_order_id`, `status`, `amount`, `payment_method_name` and `payment_url`. Order details can contain `status`, `amount`, `payment_method_name`, `payment_order_id` and `currency`. The payment responses omit null fields.

**Compatibility with earlier clients.** Clients that previously read a bare user, order, status or token now read it under `data`. In particular, the login token is at `data.token`, and the former user-list fields `total` and `data` are now `data.total` and `data.items`. Error handling uses the symbolic `error.code` in place of the former numeric `error_code`.

## Errors

Use `error.code` for program decisions and `error.message` for a human-readable explanation. For field validation, each entry in `error.fields` identifies a wire field and its constraint code, such as `email` and `INVALID_FORMAT`.

| Status | Common error codes | Meaning |
| --- | --- | --- |
| 400 | `INVALID_REQUEST`, `VALIDATION_FAILED` | The request cannot be parsed or an input violates a rule. |
| 401 | `UNAUTHORIZED` | Login failed, or credentials for a protected route are missing or invalid. |
| 403 | `FORBIDDEN` | The caller lacks permission for the action. |
| 404 | `NOT_FOUND` | The resource is absent, or the order belongs to another member. |
| 405 / 415 | `METHOD_NOT_ALLOWED` / `UNSUPPORTED_MEDIA_TYPE` | The method or request media type is unsupported. |
| 409 | `EMAIL_ALREADY_EXISTS` | The requested email is already in use. |
| 500 | `INTERNAL_SERVER_ERROR` | An unexpected application error occurred. |
| 502 | `PAYMENT_GATEWAY_ERROR` | The upstream payment operation failed. |

## Recovering a payment after a timeout

When order creation returns HTTP 502 with a `Location` header, save that path. It identifies the local order recorded before contacting MoMo.

```http
HTTP/1.1 502 Bad Gateway
Location: /api/orders/payments/42/capture
Content-Type: application/json

{"error":{"code":"PAYMENT_GATEWAY_ERROR","message":"The upstream payment service could not complete the request"}}
```

As the owner, send `PUT` to that path to reconcile the original order. The response contains `{"data":{"status":"UNPAID"}}` or `{"data":{"status":"PAID"}}`. A confirmed charge marks the order paid. Repeating the check on a paid order returns its saved status. Use `GET` on the same path to read saved details. Another `POST /api/orders` starts a new order. [Payment recovery tests](../src/test/java/com/gdsc/boilerplate/springboot/MoMoHttpPostgresEndToEndTest.java)
