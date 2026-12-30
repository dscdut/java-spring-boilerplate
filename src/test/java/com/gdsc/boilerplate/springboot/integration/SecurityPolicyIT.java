package com.gdsc.boilerplate.springboot.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.gdsc.boilerplate.springboot.iam.infrastructure.token.JwtTokens;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///security_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "jwt.secretKey=test-only-signing-key-for-integration-tests",
        "jwt.issuer=",
        "management.endpoints.web.exposure.include=health,metrics,env",
        "security.public-post-paths=/auth/login,/auth/register,/policy/public,/admin/**,"
            + "/users/cursor",
        "security.public-paths=/actuator/health,/v3/api-docs/**,/swagger-ui/**,"
            + "/api-docs,/admin/**,/policy/read,/users/cursor",
        "security.cors.allowed-origins=https://client.example",
        "security.cors.allowed-methods=GET,POST,OPTIONS",
        "security.cors.allowed-headers=Authorization,Content-Type,X-Policy-Test",
        "security.cors.exposed-headers=Location,X-Policy-Response",
        "security.cors.allow-credentials=true",
        "security.cors.max-age=37s",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=true"
    })
@AutoConfigureRestTestClient
@Import(SecurityPolicyIT.PublicPostEndpoint.class)
class SecurityPolicyIT {

    private static final String PASSWORD = "Example123";

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcTemplate database;

    @Autowired
    JwtTokens jwtTokens;

    @Test
    void publicRead_requestThread_matchesVirtualThreadSetting(
        @Value("${spring.threads.virtual.enabled}")
        boolean virtual
    ) {
        http.get().uri("/policy/read").exchange().expectStatus().isOk()
            .expectBody(Boolean.class).isEqualTo(virtual);
    }

    @Test
    void publicEndpoints_customRouteAndCorsSettings_applyConfiguredPolicy() {
        http.post().uri("/policy/public").headers(h -> {
            h.setBearerAuth("not-a-jwt");
            h.setOrigin("https://client.example");
        }).exchange().expectStatus().isOk()
            .expectHeader()
            .valueMatches(
                HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                "Location, *X-Policy-Response"
            )
            .expectBody(String.class).isEqualTo("ok");

        http.options().uri("/policy/public").headers(h -> {
            h.setOrigin("https://client.example");
            h.setAccessControlRequestMethod(HttpMethod.POST);
            h.setAccessControlRequestHeaders(List.of("X-Policy-Test"));
        }).exchange().expectStatus().isOk()
            .expectHeader()
            .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://client.example")
            .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true")
            .expectHeader()
            .valueMatches(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET, *POST, *OPTIONS")
            .expectHeader()
            .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, "X-Policy-Test")
            .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "37");

        http.options().uri("/policy/public").headers(h -> {
            h.setOrigin("https://unlisted.example");
            h.setAccessControlRequestMethod(HttpMethod.POST);
        }).exchange().expectStatus().isForbidden()
            .expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    @Test
    void registrationIgnoresInvalidBearerToken() {
        http.post().uri("/auth/register").headers(h -> h.setBearerAuth("not-a-jwt"))
            .body(
                Map.of(
                    "email",
                    "stale-token-register@example.test",
                    "full_name",
                    "Test Member",
                    "password",
                    PASSWORD,
                    "confirm_password",
                    PASSWORD
                )
            )
            .exchange().expectStatus().isCreated();
    }

    @Test
    void logoutDoesNotRedirectOrExposeAnEndpoint() {
        http.post().uri("/logout").exchange().expectStatus().isUnauthorized()
            .expectHeader().doesNotExist(HttpHeaders.LOCATION)
            .expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHORIZED");
        String token = createAndLogin("logout");
        http.post().uri("/logout").headers(h -> h.setBearerAuth(token)).exchange()
            .expectStatus().isNotFound().expectHeader().doesNotExist(HttpHeaders.LOCATION)
            .expectBody().jsonPath("$.error.code").isEqualTo("NOT_FOUND");
    }

    @Test
    void userListingAndAdminRoutesRequireAdmin() {
        String member = createAndLogin("policy-member");
        String adminEmail = "policy-admin-" + System.nanoTime() + "@example.test";
        create(adminEmail);
        database.update(
            """
                update users set role_id = (select id from role where name = 'ADMIN')
                where email = ?
                """,
            adminEmail
        );
        String admin = login(adminEmail);

        http.post().uri("/admin/policy/overlap").headers(h -> h.setBearerAuth("not-a-jwt"))
            .exchange().expectStatus().isUnauthorized()
            .expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHORIZED");
        http.post().uri("/admin/policy/overlap").headers(h -> h.setBearerAuth(member))
            .exchange().expectStatus().isForbidden()
            .expectBody().jsonPath("$.error.code").isEqualTo("FORBIDDEN");
        http.post().uri("/admin/policy/overlap").headers(h -> h.setBearerAuth(admin))
            .exchange().expectStatus().isOk().expectBody(String.class).isEqualTo("admin");

        for (String path : List.of("/users", "/users/cursor")) {
            http.get().uri(path).exchange().expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHORIZED");
            http.get().uri(path).headers(h -> h.setBearerAuth(member)).exchange().expectStatus()
                .isForbidden()
                .expectBody().jsonPath("$.error.code").isEqualTo("FORBIDDEN");
            http.get().uri(path).headers(h -> h.setBearerAuth(admin)).exchange().expectStatus()
                .isOk();
            http.head().uri(path).exchange().expectStatus().isUnauthorized();
            http.head().uri(path).headers(h -> h.setBearerAuth(member)).exchange()
                .expectStatus().isForbidden();
            http.head().uri(path).headers(h -> h.setBearerAuth(admin)).exchange()
                .expectStatus().isOk();
        }
        long adminId = database.queryForObject(
            "select id from users where email = ?",
            Long.class,
            adminEmail
        );
        http.delete().uri("/admin/users/{id}", adminId).headers(h -> h.setBearerAuth(admin))
            .exchange().expectStatus().isForbidden()
            .expectBody().jsonPath("$.error.code").isEqualTo("FORBIDDEN");
        assertThat(
            database.queryForObject(
                "select count(*) from users where id = ?",
                Long.class,
                adminId
            )
        ).isEqualTo(1L);
        String otherEmail = "policy-other-admin@example.test";
        create(otherEmail);
        database.update(
            """
                update users set role_id = (select id from role where name = 'ADMIN')
                where email = ?
                """,
            otherEmail
        );
        long otherId = database.queryForObject(
            "select id from users where email = ?",
            Long.class,
            otherEmail
        );
        http.delete().uri("/admin/users/{id}", otherId).headers(h -> h.setBearerAuth(admin))
            .exchange().expectStatus().isForbidden()
            .expectBody().jsonPath("$.error.code").isEqualTo("FORBIDDEN");
        assertThat(
            database.queryForObject(
                "select count(*) from users where id = ?",
                Long.class,
                otherId
            )
        ).isOne();
        http.delete().uri("/admin/users/999999").headers(h -> h.setBearerAuth(member)).exchange()
            .expectStatus().isForbidden()
            .expectBody().jsonPath("$.error.code").isEqualTo("FORBIDDEN");
    }

    @Test
    void cursorReturnsAnExclusiveIdAndStopsAtTheLastItem() {
        String admin = createCursorAdmin();
        long adminId = jwtTokens.getUserIdFromToken(admin);
        create("cursor-last@example.test");
        var ids = database.queryForList("select id from users order by id", Long.class);
        String path = "/users/cursor?page_size=1";
        JsonNode first = http.get().uri(path).headers(h -> h.setBearerAuth(admin)).exchange()
            .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(first.path("data").propertyNames())
            .containsExactlyInAnyOrder("items", "next_after_id");
        assertThat(first.at("/data/items").size()).isOne();
        assertThat(first.at("/data/items/0/id").longValue()).isEqualTo(ids.getFirst());
        assertThat(first.at("/data/next_after_id").longValue()).isEqualTo(ids.getFirst());

        JsonNode last = http.get().uri(path + "&after_id={id}", adminId)
            .headers(h -> h.setBearerAuth(admin)).exchange().expectStatus().isOk()
            .expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(last.at("/data/items/0/id").longValue()).isEqualTo(ids.getLast());
        assertThat(last.at("/data/next_after_id").isNull()).isTrue();
        http.get().uri(path + "&after_id={id}", ids.getLast()).headers(h -> h.setBearerAuth(admin))
            .exchange().expectStatus().isOk().expectBody().jsonPath("$.data.items").isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"after_id, 0", "page_size, 0", "page_size, 101"})
    void cursor_outOfRange_reportsInvalidField(String field, int value) {
        String admin = createCursorAdmin();
        http.get().uri("/users/cursor?" + field + "=" + value)
            .headers(h -> h.setBearerAuth(admin)).exchange().expectStatus().isBadRequest()
            .expectBody().jsonPath("$.error.code").isEqualTo("VALIDATION_FAILED")
            .jsonPath("$.error.fields[0].field").isEqualTo(field)
            .jsonPath("$.error.fields[0].code").isEqualTo("OUT_OF_RANGE");
    }

    @Test
    void cursor_nonNumericId_returnsInvalidRequest() {
        String admin = createCursorAdmin();
        http.get().uri("/users/cursor?after_id=x").headers(h -> h.setBearerAuth(admin))
            .exchange().expectStatus().isBadRequest()
            .expectBody().jsonPath("$.error.code").isEqualTo("INVALID_REQUEST");
    }

    @Test
    void unknownRoutesRequireAuthenticationBeforeReturningNotFound() {
        String member = createAndLogin("unknown-route");
        http.get().uri("/not-a-route").exchange().expectStatus().isUnauthorized()
            .expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHORIZED");
        http.get().uri("/not-a-route").headers(h -> h.setBearerAuth(member)).exchange()
            .expectStatus().isNotFound()
            .expectBody().jsonPath("$.error.code").isEqualTo("NOT_FOUND");
    }

    @Test
    void metrics_whenEnabled_requireAdminAndExposePoolUsage() {
        String path = "/actuator/metrics/hikaricp.connections.active";
        String member = createAndLogin("metrics");
        http.get().uri(path).exchange().expectStatus().isUnauthorized()
            .expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHORIZED");
        http.get().uri(path).headers(h -> h.setBearerAuth(member)).exchange()
            .expectStatus().isForbidden()
            .expectBody().jsonPath("$.error.code").isEqualTo("FORBIDDEN");

        database.update(
            "update users set role_id = (select id from role where name = 'ADMIN') where id = ?",
            Long.parseLong(JWT.decode(member).getSubject())
        );
        http.get().uri(path).headers(h -> h.setBearerAuth(member)).exchange()
            .expectStatus().isOk()
            .expectBody().jsonPath("$.measurements[0].value").isNumber();
    }

    @Test
    void onlyHealthIsPublic() {
        http.get().uri("/actuator/health").exchange().expectStatus().isOk();
        http.get().uri("/actuator/env")
            .headers(h -> h.setBearerAuth(createAndLogin("health-check"))).exchange()
            .expectStatus().isNotFound()
            .expectBody().jsonPath("$.error.code").isEqualTo("NOT_FOUND");
    }

    @Test
    void swaggerToggleEnablesApiAndUiTogether() {
        http.get().uri("/v3/api-docs").exchange().expectStatus().isOk();
        http.get().uri("/api-docs").exchange().expectStatus().is3xxRedirection();
    }

    @Test
    void acceptsLegacyNoIssuerTokenSignedWithSameKeyAndRejectsInvalidClaims() {
        String email = "legacy-" + System.nanoTime() + "@example.test";
        create(email);
        long id = database.queryForObject(
            "select id from users where email = ?",
            Long.class,
            email
        );
        String legacy = JWT.create().withSubject(Long.toString(id)).withIssuedAt(new Date())
            .withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
            .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        assertThat(jwtTokens.getUserIdFromToken(legacy)).isEqualTo(id);
        http.get().uri("/users").headers(h -> h.setBearerAuth(legacy)).exchange().expectStatus()
            .isForbidden()
            .expectBody().jsonPath("$.error.code").isEqualTo("FORBIDDEN");

        String absentSubject = JWT.create()
            .withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
            .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        String absentExpiry = JWT.create().withSubject(Long.toString(id))
            .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        String wrongKey = JWT.create().withSubject(Long.toString(id))
            .withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
            .sign(Algorithm.HMAC256("wrong-test-key"));
        String wrongIssuer = JWT.create().withSubject(Long.toString(id))
            .withIssuer("unexpected-issuer")
            .withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
            .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        String expired = JWT.create().withSubject(Long.toString(id))
            .withExpiresAt(new Date(System.currentTimeMillis() - 60_000))
            .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        for (String token : new String[]{absentSubject, absentExpiry, wrongKey, wrongIssuer,
            expired, "not.a.jwt"}) {
            JsonNode error = http.get().uri("/users").headers(h -> h.setBearerAuth(token))
                .exchange()
                .expectStatus().isUnauthorized().expectBody(JsonNode.class).returnResult()
                .getResponseBody();
            assertThat(error.at("/error/code").asString()).isEqualTo("UNAUTHORIZED");
        }
    }

    @Test
    void deletedUserTokenIsUnauthorized() {
        String token = createAndLogin("deleted");
        database.update(
            "delete from users where id = ?",
            Long.parseLong(JWT.decode(token).getSubject())
        );
        http.get().uri("/users").headers(h -> h.setBearerAuth(token)).exchange().expectStatus()
            .isUnauthorized()
            .expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHORIZED");
    }

    private String createCursorAdmin() {
        String token = createAndLogin("cursor-admin");
        database.update(
            "update users set role_id = (select id from role where name = 'ADMIN') where id = ?",
            jwtTokens.getUserIdFromToken(token)
        );
        return token;
    }

    private void create(String email) {
        http.post().uri("/auth/register").body(
            Map.of(
                "email",
                email,
                "full_name",
                "Test Member",
                "password",
                PASSWORD,
                "confirm_password",
                PASSWORD
            )
        ).exchange().expectStatus()
            .isCreated();
    }

    private String createAndLogin(String prefix) {
        String email = prefix + "-" + System.nanoTime() + "@example.test";
        create(email);
        return login(email);
    }

    private String login(String email) {
        return http.post().uri("/auth/login").body(Map.of("email", email, "password", PASSWORD))
            .exchange()
            .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody()
            .at("/data/token").asString();
    }

    @TestComponent
    @RestController
    static class PublicPostEndpoint {
        @GetMapping("/policy/read")
        boolean publicRead() {
            return Thread.currentThread().isVirtual();
        }

        @PostMapping("/policy/public")
        String publicPost() {
            return "ok";
        }

        @PostMapping("/admin/policy/overlap")
        String protectedPost() {
            return "admin";
        }
    }
}
