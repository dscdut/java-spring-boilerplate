package com.gdsc.boilerplate.springboot.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;

import com.auth0.jwt.JWT;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        // Proxy the repository spy through its interface, not its generated Mockito class.
        "spring.aop.proxy-target-class=false",
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///auth_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "app.pagination.max-page-size=12",
        "jwt.secretKey=test-only-signing-key-for-integration-tests",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=true"
    })
@AutoConfigureRestTestClient
@Import(AuthenticationIT.UnexpectedFailureEndpoint.class)
class AuthenticationIT {

    @Autowired
    private RestTestClient http;

    @Autowired
    private JdbcTemplate database;

    @MockitoSpyBean
    private UserRepository users;

    @Autowired
    private UserDetailsService userDetailsService;

    @Autowired
    private com.gdsc.boilerplate.springboot.iam.infrastructure.token.JwtProperties jwtProperties;

    @Test
    void databaseFailureDuringTokenAuthenticationReturnsSafe500() {
        String token = memberToken("database-failure");
        long userId = Long.parseLong(JWT.decode(token).getSubject());
        doThrow(new DataAccessResourceFailureException("sensitive database connection detail"))
            .when(users).findRoleNameByUserId(userId);

        JsonNode failure = http.put().uri("/users").headers(h -> h.setBearerAuth(token))
            .body(
                Map.of(
                    "email",
                    "db-failure-update@example.test",
                    "full_name",
                    "Updated Name"
                )
            )
            .exchange().expectStatus().isEqualTo(500).expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(failure, "INTERNAL_SERVER_ERROR");
        assertThat(failure.at("/error/message").asString())
            .isEqualTo("An unexpected error occurred");
        assertThat(failure.toString()).doesNotContain(
            "sensitive",
            "DataAccessResourceFailureException",
            "stack",
            "trace"
        );
        assertThat(
            database.queryForObject(
                "select count(*) from users where email = ?",
                Long.class,
                "db-failure-update@example.test"
            )
        ).isZero();
    }

    @Test
    void login_credentialLookupFails_returnsSafeInternalServerError() {
        String email = "unavailable@example.test";
        doThrow(new DataAccessResourceFailureException("sensitive database detail"))
            .when(users).findByEmail(email);

        JsonNode failure = http.post().uri("/auth/login")
            .body(Map.of("email", email, "password", "Example123"))
            .exchange().expectStatus().isEqualTo(500).expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(failure, "INTERNAL_SERVER_ERROR");
        assertThat(failure.toString()).doesNotContain(
            "sensitive",
            "DataAccessResourceFailureException",
            "Example123"
        );
    }

    @Test
    void registeredMemberCanLogInAndUpdateTheirProfileWithTheIssuedToken() {
        String email = "member.test+tag@foo-bar.example.test";
        String password = "Example123";
        String fullName = "Nguyễn Văn An";
        Map<String, String> registration = Map.of(
            "email",
            email,
            "full_name",
            fullName,
            "password",
            password,
            "confirm_password",
            password
        );

        EntityExchangeResult<JsonNode> registered = http.post().uri("/auth/register")
            .body(registration)
            .exchange().expectStatus().isCreated().expectBody(JsonNode.class).returnResult();
        JsonNode envelope = registered.getResponseBody();

        assertThat(envelope.propertyNames()).containsExactly("data");
        JsonNode member = envelope.get("data");
        assertThat(member.propertyNames()).containsExactlyInAnyOrder("id", "email", "full_name");
        assertThat(member.get("email").asString()).isEqualTo(email);
        assertThat(member.get("full_name").asString()).isEqualTo(fullName);
        Long storedId = database.queryForObject(
            "select id from users where email = ?",
            Long.class,
            email
        );
        assertThat(member.get("id").longValue()).isEqualTo(storedId);

        EntityExchangeResult<JsonNode> login = http.post().uri("/auth/login")
            .body(Map.of("email", email, "password", password)).exchange()
            .expectStatus().isOk().expectBody(JsonNode.class).returnResult();
        assertThat(login.getResponseBody().propertyNames()).containsExactly("data");
        assertThat(login.getResponseBody().get("data").propertyNames()).containsExactly("token");
        String token = login.getResponseBody().get("data").get("token").asString();
        DecodedJWT claims = JWT.decode(token);
        assertThat(claims.getSubject()).isEqualTo(storedId.toString());
        assertThat(claims.getExpiresAt()).isAfter(claims.getIssuedAt());

        String newEmail = "updated@example.test";
        String updatedName = "Nguye\u0302\u0303n Minh-An";
        Map<String, String> profile = Map.of("email", newEmail, "full_name", updatedName);
        EntityExchangeResult<JsonNode> updated = http.put().uri("/users")
            .headers(headers -> headers.setBearerAuth(token)).body(profile).exchange()
            .expectStatus().isOk().expectBody(JsonNode.class).returnResult();
        assertThat(updated.getResponseBody().propertyNames()).containsExactly("data");
        JsonNode user = updated.getResponseBody().get("data");
        assertThat(user.propertyNames()).containsExactlyInAnyOrder(
            "id",
            "email",
            "full_name",
            "role"
        );
        assertThat(user.get("id").longValue()).isEqualTo(storedId);
        assertThat(user.get("email").asString()).isEqualTo(newEmail);
        assertThat(user.get("full_name").asString()).isEqualTo(updatedName);
        assertThat(user.at("/role/name").asString()).isEqualTo("MEMBER");
    }

    @Test
    void loginDetailsUseTheAccountIdAndDoNotExposeThePasswordHashInLogs() {
        String email = "access-snapshot@example.test";
        String password = "Example123";
        http.post().uri("/auth/register").body(
            Map.of(
                "email",
                email,
                "full_name",
                "Snapshot Member",
                "password",
                password,
                "confirm_password",
                password
            )
        ).exchange().expectStatus().isCreated();
        Long id = database.queryForObject(
            "select id from users where email = ?",
            Long.class,
            email
        );

        var details = userDetailsService.loadUserByUsername(email);
        assertThat(details.getUsername()).isEqualTo(id.toString());
        assertThat(details.getPassword()).isNotBlank().isNotEqualTo(password);
        assertThat(details.toString()).doesNotContain(details.getPassword());
        assertThat(details.getAuthorities()).extracting("authority").containsExactly("MEMBER");
    }

    @Test
    void authenticate_atBcryptUtf8Boundary_acceptsOnlyTheOriginalPassword() {
        String email = "bcrypt-boundary@example.test";
        String password = "A1" + "é".repeat(35);
        String overLimit = password + "x";
        assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(72);

        http.post().uri("/auth/register")
            .body(
                Map.of(
                    "email",
                    email,
                    "full_name",
                    "Boundary Member",
                    "password",
                    password,
                    "confirm_password",
                    password
                )
            )
            .exchange().expectStatus().isCreated();
        JsonNode invalid = http.post().uri("/auth/register")
            .body(
                Map.of(
                    "email",
                    "overlong@example.test",
                    "full_name",
                    "Boundary Member",
                    "password",
                    overLimit,
                    "confirm_password",
                    overLimit
                )
            )
            .exchange().expectStatus().isBadRequest().expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(invalid, "VALIDATION_FAILED");
        assertThat(invalid.at("/error/fields/0/field").asString()).isEqualTo("password");
        assertThat(invalid.at("/error/fields/0/code").asString()).isEqualTo("INVALID_LENGTH");
        assertThat(invalid.toString()).doesNotContain(password);

        http.post().uri("/auth/login").body(Map.of("email", email, "password", password))
            .exchange().expectStatus().isOk();
        JsonNode failure = http.post().uri("/auth/login")
            .body(Map.of("email", email, "password", overLimit))
            .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class)
            .returnResult().getResponseBody();

        assertError(failure, "UNAUTHORIZED");
        assertThat(failure.toString()).doesNotContain(password);
    }

    @Test
    void accountWrites_accept255CharactersAndRejectLongerFields() {
        String fullName = "Đ".repeat(255);
        String email = "a".repeat(242) + "@example.test";
        String password = "Example123";
        Map<String, String> registration = Map.of(
            "email",
            email,
            "full_name",
            fullName,
            "password",
            password,
            "confirm_password",
            password
        );
        JsonNode account = http.post().uri("/auth/register").body(registration)
            .exchange().expectStatus().isCreated().expectBody(JsonNode.class).returnResult()
            .getResponseBody();
        long id = account.at("/data/id").longValue();
        String member = http.post().uri("/auth/login")
            .body(Map.of("email", email, "password", password))
            .exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult()
            .getResponseBody()
            .at("/data/token").asString();
        String admin = adminToken("field-length");
        long roleId = database.queryForObject(
            "select role_id from users where id = ?",
            Long.class,
            id
        );

        http.put().uri("/users").headers(h -> h.setBearerAuth(member))
            .body(Map.of("full_name", fullName, "email", email)).exchange().expectStatus()
            .isOk();
        http.put().uri("/admin/users/{id}", id).headers(h -> h.setBearerAuth(admin))
            .body(Map.of("full_name", fullName, "email", email, "role_id", roleId)).exchange()
            .expectStatus().isOk();

        String longName = fullName + "A";
        String longEmail = "a" + email;
        assertAccountFieldsRejected(
            "INVALID_LENGTH",
            http.post().uri("/auth/register").body(
                Map.of(
                    "full_name",
                    longName,
                    "email",
                    longEmail,
                    "password",
                    password,
                    "confirm_password",
                    password
                )
            ).exchange()
        );
        assertAccountFieldsRejected(
            "INVALID_LENGTH",
            http.put().uri("/users").headers(h -> h.setBearerAuth(member))
                .body(Map.of("full_name", longName, "email", longEmail)).exchange()
        );
        assertAccountFieldsRejected(
            "INVALID_LENGTH",
            http.put().uri("/admin/users/{id}", id).headers(h -> h.setBearerAuth(admin))
                .body(Map.of("full_name", longName, "email", longEmail, "role_id", roleId))
                .exchange()
        );
    }

    @Test
    void updateProfile_rejectsMisplacedMarksAndSeparators() {
        String token = memberToken("invalid-name");
        for (String name : List.of("\u0301An", "An \u0301Lê", "Lê-", "An1")) {
            http.put().uri("/users").headers(h -> h.setBearerAuth(token))
                .body(Map.of("full_name", name, "email", "an@example.test")).exchange()
                .expectStatus().isBadRequest().expectBody()
                .jsonPath("$.error.fields[0].field").isEqualTo("full_name")
                .jsonPath("$.error.fields[0].code").isEqualTo("INVALID_FORMAT");
        }
    }

    @Test
    void accountWrites_rejectMalformedNamesAndEmailLabels() {
        String member = memberToken("format");
        String admin = adminToken("format-admin");
        long id = Long.parseLong(JWT.decode(member).getSubject());
        String name = "Alice  Doe";
        for (String email : List.of(
            "alice@foo..example.test",
            "alice@-foo.example.test",
            "alice@foo-.example.test",
            "alice@" + "a".repeat(64) + ".test",
            ".alice@example.test",
            "alice.@example.test",
            "alice..doe@example.test"
        )) {
            assertAccountFieldsRejected(
                "INVALID_FORMAT",
                http.post().uri("/auth/register").body(
                    Map.of(
                        "full_name",
                        name,
                        "email",
                        email,
                        "password",
                        "Example123",
                        "confirm_password",
                        "Example123"
                    )
                ).exchange()
            );
            assertAccountFieldsRejected(
                "INVALID_FORMAT",
                http.put().uri("/users").headers(h -> h.setBearerAuth(member))
                    .body(Map.of("full_name", name, "email", email)).exchange()
            );
            assertAccountFieldsRejected(
                "INVALID_FORMAT",
                http.put().uri("/admin/users/{id}", id).headers(h -> h.setBearerAuth(admin))
                    .body(Map.of("full_name", name, "email", email, "role_id", 1)).exchange()
            );
        }
    }

    private void assertAccountFieldsRejected(String code, RestTestClient.ResponseSpec response) {
        response.expectStatus().isBadRequest().expectBody()
            .jsonPath("$.error.code").isEqualTo("VALIDATION_FAILED")
            .jsonPath("$.error.fields[0].field").isEqualTo("email")
            .jsonPath("$.error.fields[0].code").isEqualTo(code)
            .jsonPath("$.error.fields[1].field").isEqualTo("full_name")
            .jsonPath("$.error.fields[1].code").isEqualTo(code);
    }

    @Test
    void listUsers_pageSizeExceedsConfiguredMaximum_returnsFieldError() {
        String token = adminToken("page-limit");
        http.get().uri("/users?page_size=12").headers(h -> h.setBearerAuth(token))
            .exchange().expectStatus().isOk();
        http.get().uri("/users?page_size=13").headers(h -> h.setBearerAuth(token))
            .exchange().expectStatus().isBadRequest().expectBody()
            .jsonPath("$.error.code").isEqualTo("VALIDATION_FAILED")
            .jsonPath("$.error.fields[0].field").isEqualTo("page_size")
            .jsonPath("$.error.fields[0].code").isEqualTo("OUT_OF_RANGE");
    }

    @Test
    void listUsers_offsetExceedsJpaLimit_returnsFieldError() {
        String token = adminToken("page-offset");
        http.get().uri("/users?page=214748366&page_size=10").headers(h -> h.setBearerAuth(token))
            .exchange().expectStatus().isBadRequest().expectBody()
            .jsonPath("$.error.code").isEqualTo("VALIDATION_FAILED")
            .jsonPath("$.error.fields[0].field").isEqualTo("page")
            .jsonPath("$.error.fields[0].code").isEqualTo("OUT_OF_RANGE");
    }

    @Test
    void metrics_defaultConfiguration_notExposed() {
        String token = adminToken("metrics");
        http.get().uri("/actuator/metrics").headers(h -> h.setBearerAuth(token))
            .exchange().expectStatus().isNotFound().expectBody()
            .jsonPath("$.error.code").isEqualTo("NOT_FOUND");
    }

    @Test
    void listUsers_consecutivePages_returnAccountsInAscendingIdOrder() {
        String token = adminToken("page-order");
        memberToken("page-order-member");
        var ids = database.queryForList("select id from users order by id limit 2", Long.class);
        for (int page = 1; page <= 2; page++) {
            JsonNode body = http.get().uri("/users?page_size=1&page={page}", page)
                .headers(h -> h.setBearerAuth(token))
                .exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult()
                .getResponseBody();
            assertThat(body.at("/data/items").size()).isOne();
            assertThat(body.at("/data/items/0/id").longValue()).isEqualTo(ids.get(page - 1));
        }
    }

    @Test
    void userPageUsesDataEnvelopeWithItems() {
        EntityExchangeResult<JsonNode> response = http.get().uri("/users?page_size=10&page=1")
            .headers(h -> h.setBearerAuth(adminToken("page-reader"))).exchange()
            .expectStatus().isOk().expectBody(JsonNode.class).returnResult();
        JsonNode body = response.getResponseBody();

        assertThat(body.propertyNames()).containsExactly("data");
        assertThat(body.get("data").propertyNames()).containsExactlyInAnyOrder("total", "items");
        assertThat(body.get("data").get("items").isArray()).isTrue();
    }

    @Test
    void actuatorHealthRemainsRaw() {
        JsonNode health = http.get().uri("/actuator/health").exchange().expectStatus().isOk()
            .expectBody(JsonNode.class).returnResult().getResponseBody();

        assertThat(health.has("status")).isTrue();
        assertThat(health.has("data")).isFalse();
    }

    @Test
    void adminDeleteKeepsNoContentAndEmptyBody() {
        String adminEmail = "admin-envelope@example.test";
        String password = "Example123";
        http.post().uri("/auth/register")
            .body(
                Map.of(
                    "email",
                    adminEmail,
                    "full_name",
                    "Test Admin",
                    "password",
                    password,
                    "confirm_password",
                    password
                )
            )
            .exchange().expectStatus().isCreated();
        database.update(
            """
                update users set role_id = (select id from role where name = 'ADMIN')
                where email = ?
                """,
            adminEmail
        );
        EntityExchangeResult<JsonNode> targetResponse = http.post().uri("/auth/register")
            .body(
                Map.of(
                    "email",
                    "delete-target@example.test",
                    "full_name",
                    "Delete Target",
                    "password",
                    password,
                    "confirm_password",
                    password
                )
            )
            .exchange()
            .expectStatus().isCreated().expectBody(JsonNode.class).returnResult();
        long targetId = targetResponse.getResponseBody().get("data").get("id").longValue();
        JsonNode login = http.post().uri("/auth/login")
            .body(Map.of("email", adminEmail, "password", password))
            .exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult()
            .getResponseBody();
        String token = login.get("data").get("token").asString();

        http.delete().uri("/admin/users/{id}", targetId)
            .headers(headers -> headers.setBearerAuth(token))
            .exchange().expectStatus().isNoContent().expectBody().isEmpty();
    }

    @Test
    void missingAndInvalidCredentialsReturnTheStandard401Envelope() {
        JsonNode missing = http.put().uri("/users")
            .body(Map.of("email", "x@example.test", "full_name", "Example"))
            .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class)
            .returnResult().getResponseBody();

        assertError(missing, "UNAUTHORIZED");

        String token = memberToken("jwt-errors");
        JsonNode invalid = http.put().uri("/users").headers(h -> h.setBearerAuth("not-a-jwt"))
            .body(Map.of("email", "x@example.test", "full_name", "Example"))
            .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class)
            .returnResult().getResponseBody();

        assertError(invalid, "UNAUTHORIZED");

        String email = "bad-password-" + System.nanoTime() + "@example.test";
        String password = "Example123";
        http.post().uri("/auth/register")
            .body(
                Map.of(
                    "email",
                    email,
                    "full_name",
                    "Test Member",
                    "password",
                    password,
                    "confirm_password",
                    password
                )
            )
            .exchange().expectStatus().isCreated();
        JsonNode badLogin = http.post().uri("/auth/login")
            .body(Map.of("email", email, "password", "WrongPass123!"))
            .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class)
            .returnResult().getResponseBody();

        assertError(badLogin, "UNAUTHORIZED");
        JsonNode unknownEmail = http.post().uri("/auth/login")
            .body(Map.of("email", "missing-account@example.test", "password", password))
            .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class)
            .returnResult().getResponseBody();

        assertThat(unknownEmail).isEqualTo(badLogin);

        String missingExpiry = JWT.create().withSubject(JWT.decode(token).getSubject())
            .sign(
                com.auth0.jwt.algorithms.Algorithm
                    .HMAC256(jwtProperties.getSecretKey().getBytes())
            );
        JsonNode expiredShape = http.put().uri("/users")
            .headers(h -> h.setBearerAuth(missingExpiry))
            .body(Map.of("email", "x@example.test", "full_name", "Example"))
            .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class)
            .returnResult().getResponseBody();

        assertError(expiredShape, "UNAUTHORIZED");
        assertThat(token).isNotBlank();
    }

    @Test
    void authenticatedCallerWithoutAdminAuthorityGets403() {
        String token = memberToken("member-forbidden");
        JsonNode error = http.delete().uri("/admin/users/1").headers(h -> h.setBearerAuth(token))
            .exchange().expectStatus().isForbidden().expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(error, "FORBIDDEN");
    }

    @Test
    void register_nonStringName_returnsInvalidRequest() {
        for (Object name : List.of(true, 123, 1.5)) {
            http.post().uri("/auth/register")
                .body(
                    Map.of(
                        "email",
                        "wrong-type@example.test",
                        "full_name",
                        name,
                        "password",
                        "Example123",
                        "confirm_password",
                        "Example123"
                    )
                )
                .exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.error.code").isEqualTo("INVALID_REQUEST");
        }
    }

    @Test
    void updateUser_nonIntegerRoleId_returnsInvalidRequestAndPreservesMemberRole() {
        String admin = adminToken("strict-admin");
        long id = Long.parseLong(JWT.decode(memberToken("strict-member")).getSubject());
        long adminRole = database.queryForObject(
            "select id from role where name = 'ADMIN'",
            Long.class
        );

        for (Object role : List.of(adminRole + 0.9, Long.toString(adminRole), "")) {
            http.put().uri("/admin/users/{id}", id).headers(h -> h.setBearerAuth(admin))
                .body(
                    Map.of("email", "strict@example.test", "full_name", "Member", "role_id", role)
                )
                .exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.error.code").isEqualTo("INVALID_REQUEST");
        }

        assertThat(
            database.queryForObject(
                "select name from role where id = (select role_id from users where id = ?)",
                String.class,
                id
            )
        ).isEqualTo("MEMBER");
    }

    @Test
    void malformedJsonAndFieldValidationReturnStableCodesAndWireNames() {
        JsonNode malformed = http.post().uri("/auth/register")
            .contentType(MediaType.APPLICATION_JSON).body("{")
            .exchange().expectStatus().isBadRequest().expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(malformed, "INVALID_REQUEST");

        JsonNode validation = http.post().uri("/auth/register")
            .body(
                Map.of(
                    "email",
                    "bad",
                    "full_name",
                    "",
                    "password",
                    "x",
                    "confirm_password",
                    "x"
                )
            )
            .exchange().expectStatus().isBadRequest().expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(validation, "VALIDATION_FAILED");
        assertThat(validation.at("/error/fields").toString()).isEqualTo(
            "[{\"field\":\"email\",\"code\":\"INVALID_FORMAT\"},"
                + "{\"field\":\"full_name\",\"code\":\"INVALID_FORMAT\"},"
                + "{\"field\":\"full_name\",\"code\":\"REQUIRED\"},"
                + "{\"field\":\"password\",\"code\":\"INVALID_FORMAT\"}]"
        );
        assertThat(validation.at("/error/message").asString())
            .isEqualTo("Request validation failed");

        JsonNode badPage = http.get().uri("/users?page=0")
            .headers(h -> h.setBearerAuth(adminToken("page-validation")))
            .exchange().expectStatus().isBadRequest()
            .expectBody(JsonNode.class).returnResult().getResponseBody();

        assertError(badPage, "VALIDATION_FAILED");
        assertThat(badPage.at("/error/fields").toString()).contains("page", "OUT_OF_RANGE");
    }

    @Test
    void resourceAndBindingErrorsUseStandardEnvelopesAndKeepMvcHeaders() {
        String token = memberToken("mvc-errors");
        JsonNode missing = http.get().uri("/missing-route").headers(h -> h.setBearerAuth(token))
            .exchange()
            .expectStatus().isNotFound().expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(missing, "NOT_FOUND");

        var method = http.post().uri("/users").headers(h -> h.setBearerAuth(token)).exchange()
            .expectStatus().isEqualTo(405).expectBody(JsonNode.class).returnResult();
        assertError(method.getResponseBody(), "METHOD_NOT_ALLOWED");
        assertThat(method.getResponseHeaders().getAllow()).contains(
            org.springframework.http.HttpMethod.GET,
            org.springframework.http.HttpMethod.PUT
        );

        var media = http.put().uri("/users").headers(h -> h.setBearerAuth(token))
            .contentType(MediaType.TEXT_PLAIN).body("nope")
            .exchange().expectStatus().isEqualTo(415).expectBody(JsonNode.class).returnResult();
        assertError(media.getResponseBody(), "UNSUPPORTED_MEDIA_TYPE");
        assertThat(media.getResponseHeaders().getFirst("Accept")).contains("application/json");

        String adminToken = adminToken("invalid-path");
        JsonNode badId = http.delete().uri("/admin/users/not-a-number")
            .headers(h -> h.setBearerAuth(adminToken)).exchange()
            .expectStatus().isBadRequest().expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(badId, "INVALID_REQUEST");
    }

    @Test
    void unrelatedConstraintViolationReturnsSafe500AndRollsBack() {
        String token = memberToken("constraint");
        long userId = Long.parseLong(JWT.decode(token).getSubject());
        String email = "constraint-update@example.test";
        var failure = new ConstraintViolationException(
            "sensitive database detail",
            new SQLException(),
            "fk_users_role"
        );
        doThrow(new DataIntegrityViolationException("write failed", failure))
            .when(users).findAccountById(userId);

        JsonNode error = http.put().uri("/users").headers(h -> h.setBearerAuth(token))
            .body(Map.of("email", email, "full_name", "Updated Name"))
            .exchange().expectStatus().isEqualTo(500).expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(error, "INTERNAL_SERVER_ERROR");
        assertThat(error.toString()).doesNotContain("sensitive", "fk_users_role");
        assertThat(users.findByEmail(email)).isEmpty();
    }

    @Test
    void duplicateEmailReturnsConflict() {
        String email = "conflict-" + System.nanoTime() + "@example.test";
        Map<String, String> registration = Map.of(
            "email",
            email,
            "full_name",
            "Test Member",
            "password",
            "Example123",
            "confirm_password",
            "Example123"
        );
        http.post().uri("/auth/register").body(registration).exchange().expectStatus().isCreated();
        JsonNode conflict = http.post().uri("/auth/register").body(registration).exchange()
            .expectStatus().isEqualTo(409).expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(conflict, "EMAIL_ALREADY_EXISTS");
    }

    @Test
    void unexpectedServerErrorDoesNotExposeExceptionDetails() {
        String token = memberToken("unexpected");
        JsonNode failure = http.get().uri("/test-only/failure").headers(h -> h.setBearerAuth(token))
            .exchange()
            .expectStatus().is5xxServerError().expectBody(JsonNode.class).returnResult()
            .getResponseBody();

        assertError(failure, "INTERNAL_SERVER_ERROR");
        assertThat(failure.toString()).doesNotContain(
            "sensitive internal detail",
            "IllegalStateException",
            "stack trace"
        );
    }

    private String memberToken(String prefix) {
        String email = prefix + "-" + System.nanoTime() + "@example.test";
        String password = "Example123";
        http.post().uri("/auth/register")
            .body(
                Map.of(
                    "email",
                    email,
                    "full_name",
                    "Test Member",
                    "password",
                    password,
                    "confirm_password",
                    password
                )
            )
            .exchange().expectStatus().isCreated();
        return http.post().uri("/auth/login").body(Map.of("email", email, "password", password))
            .exchange()
            .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody()
            .at("/data/token").asString();
    }

    private String adminToken(String prefix) {
        String email = prefix + "-" + System.nanoTime() + "@example.test";
        String password = "Example123";
        http.post().uri("/auth/register")
            .body(
                Map.of(
                    "email",
                    email,
                    "full_name",
                    "Test Admin",
                    "password",
                    password,
                    "confirm_password",
                    password
                )
            )
            .exchange().expectStatus().isCreated();
        database.update(
            """
                update users set role_id = (select id from role where name = 'ADMIN')
                where email = ?
                """,
            email
        );
        return http.post().uri("/auth/login").body(Map.of("email", email, "password", password))
            .exchange()
            .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody()
            .at("/data/token").asString();
    }

    private void assertError(JsonNode response, String code) {
        assertThat(response.propertyNames()).containsExactly("error");
        assertThat(response.at("/error/code").asString()).isEqualTo(code);
        assertThat(response.at("/error/message").asString()).isNotBlank();
        if (code.equals("VALIDATION_FAILED")) {
            assertThat(response.at("/error").propertyNames()).containsExactly(
                "code",
                "message",
                "fields"
            );
        } else {
            assertThat(response.at("/error").propertyNames()).containsExactly("code", "message");
        }
    }

    @RestController
    static class UnexpectedFailureEndpoint {
        @GetMapping("/test-only/failure")
        void fail() {
            throw new IllegalStateException("sensitive internal detail");
        }
    }

}
