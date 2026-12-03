package com.gdsc.boilerplate.springboot;

import com.auth0.jwt.JWT;
import com.auth0.jwt.interfaces.DecodedJWT;
import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.dao.DataAccessResourceFailureException;
import com.gdsc.boilerplate.springboot.security.service.UserDetailsServiceImpl;
import static org.mockito.Mockito.doThrow;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.gdsc.boilerplate.springboot.service.OrderService;
import com.gdsc.boilerplate.springboot.exceptions.PaymentGatewayException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///auth_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "jwt.secretKey=test-only-signing-key-for-integration-tests",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=true",
        "payment.momo.enabled=true",
        "payment.momo.base-url=http://127.0.0.1:1",
        "payment.momo.partner-code=test-partner",
        "payment.momo.access-key=test-access",
        "payment.momo.secret-key=test-secret",
        "payment.momo.return-url=https://example.invalid/return",
        "payment.momo.notify-url=https://example.invalid/notify",
        "payment.momo.read-timeout=250ms"
})
@AutoConfigureRestTestClient
@Import(AuthenticationIntegrationTest.UnexpectedFailureEndpoint.class)
class AuthenticationIntegrationTest {

    @Autowired
    private RestTestClient http;

    @Autowired
    private JdbcTemplate database;

    @MockitoBean
    private OrderService orderService;

    @Autowired
    private com.gdsc.boilerplate.springboot.security.jwt.JwtProperties jwtProperties;

    @MockitoSpyBean
    private UserDetailsServiceImpl userDetailsService;

    @Test
    void databaseFailureDuringTokenAuthenticationReturnsSafe500() {
        String token = memberToken("database-failure");
        long userId = Long.parseLong(JWT.decode(token).getSubject());
        doThrow(new DataAccessResourceFailureException("sensitive database connection detail"))
                .when(userDetailsService).loadUserByUserId(userId);

        JsonNode failure = http.put().uri("/users").headers(h -> h.setBearerAuth(token))
                .body(Map.of("email", "db-failure-update@example.test", "full_name", "Updated Name"))
                .exchange().expectStatus().isEqualTo(500).expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(failure, "INTERNAL_SERVER_ERROR");
        assertThat(failure.at("/error/message").asString()).isEqualTo("An unexpected error occurred");
        assertThat(failure.toString()).doesNotContain("sensitive", "DataAccessResourceFailureException", "stack", "trace");
        assertThat(database.queryForObject("select count(*) from users where email = ?", Long.class,
                "db-failure-update@example.test")).isZero();
    }

    @Test
    void registeredMemberCanLogInAndUpdateTheirProfileWithTheIssuedToken() {
        String email = "member@example.test";
        String password = "Example123";
        Map<String, String> registration = Map.of(
                "email", email, "full_name", "Test Member",
                "password", password, "confirm_password", password);

        EntityExchangeResult<JsonNode> registered = http.post().uri("/auth/register").body(registration)
                .exchange().expectStatus().isCreated().expectBody(JsonNode.class).returnResult();
        JsonNode envelope = registered.getResponseBody();
        assertThat(envelope.propertyNames()).containsExactly("data");
        JsonNode member = envelope.get("data");
        assertThat(member.propertyNames()).containsExactlyInAnyOrder("id", "email", "full_name");
        assertThat(member.get("email").asString()).isEqualTo(email);
        assertThat(member.get("full_name").asString()).isEqualTo("Test Member");
        Long storedId = database.queryForObject("select id from users where email = ?", Long.class, email);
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
        Map<String, String> profile = Map.of("email", newEmail, "full_name", "Updated Member");
        EntityExchangeResult<JsonNode> updated = http.put().uri("/users")
                .headers(headers -> headers.setBearerAuth(token)).body(profile).exchange()
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult();
        assertThat(updated.getResponseBody().propertyNames()).containsExactly("data");
        JsonNode user = updated.getResponseBody().get("data");
        assertThat(user.propertyNames()).containsExactlyInAnyOrder("id", "email", "full_name", "role");
        assertThat(user.get("id").longValue()).isEqualTo(storedId);
        assertThat(user.get("email").asString()).isEqualTo(newEmail);
        assertThat(user.get("full_name").asString()).isEqualTo("Updated Member");
        assertThat(user.at("/role/name").asString()).isEqualTo("MEMBER");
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
        http.post().uri("/auth/register").body(Map.of("email", adminEmail, "full_name", "Test Admin",
                "password", password, "confirm_password", password)).exchange().expectStatus().isCreated();
        database.update("update users set role_id = (select id from role where name = 'ADMIN') where email = ?", adminEmail);
        EntityExchangeResult<JsonNode> targetResponse = http.post().uri("/auth/register").body(Map.of(
                "email", "delete-target@example.test", "full_name", "Delete Target",
                "password", password, "confirm_password", password)).exchange()
                .expectStatus().isCreated().expectBody(JsonNode.class).returnResult();
        long targetId = targetResponse.getResponseBody().get("data").get("id").longValue();
        JsonNode login = http.post().uri("/auth/login").body(Map.of("email", adminEmail, "password", password))
                .exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        String token = login.get("data").get("token").asString();

        http.delete().uri("/admin/users/{id}", targetId).headers(headers -> headers.setBearerAuth(token))
                .exchange().expectStatus().isNoContent().expectBody().isEmpty();
    }

    @Test
    void missingAndInvalidCredentialsReturnTheStandard401Envelope() {
        JsonNode missing = http.put().uri("/users").body(Map.of("email", "x@example.test", "full_name", "Example"))
                .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(missing, "UNAUTHORIZED");

        String token = memberToken("jwt-errors");
        JsonNode invalid = http.put().uri("/users").headers(h -> h.setBearerAuth("not-a-jwt"))
                .body(Map.of("email", "x@example.test", "full_name", "Example"))
                .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(invalid, "UNAUTHORIZED");

        String email = "bad-password-" + System.nanoTime() + "@example.test";
        String password = "Example123";
        http.post().uri("/auth/register").body(Map.of("email", email, "full_name", "Test Member", "password", password,
                "confirm_password", password)).exchange().expectStatus().isCreated();
        JsonNode badLogin = http.post().uri("/auth/login").body(Map.of("email", email, "password", "WrongPass123!"))
                .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(badLogin, "UNAUTHORIZED");
        String missingExpiry = JWT.create().withSubject(JWT.decode(token).getSubject())
                .sign(com.auth0.jwt.algorithms.Algorithm.HMAC256(jwtProperties.getSecretKey().getBytes()));
        JsonNode expiredShape = http.put().uri("/users").headers(h -> h.setBearerAuth(missingExpiry))
                .body(Map.of("email", "x@example.test", "full_name", "Example"))
                .exchange().expectStatus().isUnauthorized().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(expiredShape, "UNAUTHORIZED");
        assertThat(token).isNotBlank();
    }

    @Test
    void authenticatedCallerWithoutAdminAuthorityGets403() {
        String token = memberToken("member-forbidden");
        JsonNode error = http.delete().uri("/admin/users/1").headers(h -> h.setBearerAuth(token))
                .exchange().expectStatus().isForbidden().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(error, "FORBIDDEN");
    }

    @Test
    void malformedJsonAndFieldValidationReturnStableCodesAndWireNames() {
        JsonNode malformed = http.post().uri("/auth/register").contentType(MediaType.APPLICATION_JSON).body("{")
                .exchange().expectStatus().isBadRequest().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(malformed, "INVALID_REQUEST");

        JsonNode validation = http.post().uri("/auth/register").body(Map.of("email", "bad", "full_name", "", "password", "x", "confirm_password", "x"))
                .exchange().expectStatus().isBadRequest().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(validation, "VALIDATION_FAILED");
        assertThat(validation.at("/error/fields").toString()).isEqualTo("[{\"field\":\"email\",\"code\":\"INVALID_FORMAT\"},{\"field\":\"full_name\",\"code\":\"INVALID_FORMAT\"},{\"field\":\"full_name\",\"code\":\"REQUIRED\"},{\"field\":\"password\",\"code\":\"INVALID_FORMAT\"}]");
        assertThat(validation.at("/error/message").asString()).isEqualTo("Request validation failed");

        JsonNode badPage = http.get().uri("/users?page=0").headers(h -> h.setBearerAuth(adminToken("page-validation")))
                .exchange().expectStatus().isBadRequest()
                .expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(badPage, "VALIDATION_FAILED");
        assertThat(badPage.at("/error/fields").toString()).contains("page", "OUT_OF_RANGE");
    }

    @Test
    void resourceAndBindingErrorsUseStandardEnvelopesAndKeepMvcHeaders() {
        String token = memberToken("mvc-errors");
        JsonNode missing = http.get().uri("/missing-route").headers(h -> h.setBearerAuth(token)).exchange()
                .expectStatus().isNotFound().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(missing, "NOT_FOUND");

        var method = http.post().uri("/users").headers(h -> h.setBearerAuth(token)).exchange()
                .expectStatus().isEqualTo(405).expectBody(JsonNode.class).returnResult();
        assertError(method.getResponseBody(), "METHOD_NOT_ALLOWED");
        assertThat(method.getResponseHeaders().getAllow()).contains(org.springframework.http.HttpMethod.GET, org.springframework.http.HttpMethod.PUT);

        var media = http.put().uri("/users").headers(h -> h.setBearerAuth(token)).contentType(MediaType.TEXT_PLAIN).body("nope")
                .exchange().expectStatus().isEqualTo(415).expectBody(JsonNode.class).returnResult();
        assertError(media.getResponseBody(), "UNSUPPORTED_MEDIA_TYPE");
        assertThat(media.getResponseHeaders().getFirst("Accept")).contains("application/json");

        String adminToken = adminToken("invalid-path");
        JsonNode badId = http.delete().uri("/admin/users/not-a-number").headers(h -> h.setBearerAuth(adminToken)).exchange()
                .expectStatus().isBadRequest().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(badId, "INVALID_REQUEST");
    }

    @Test
    void emailConflictAndUpstreamFailureUseTheirSpecificStatuses() throws Exception {
        String email = "conflict-" + System.nanoTime() + "@example.test";
        Map<String, String> registration = Map.of("email", email, "full_name", "Test Member", "password", "Example123", "confirm_password", "Example123");
        http.post().uri("/auth/register").body(registration).exchange().expectStatus().isCreated();
        JsonNode conflict = http.post().uri("/auth/register").body(registration).exchange()
                .expectStatus().isEqualTo(409).expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(conflict, "EMAIL_ALREADY_EXISTS");

        String token = memberToken("upstream");
        when(orderService.createOrder(anyLong(), any())).thenThrow(new PaymentGatewayException());
        JsonNode upstream = http.post().uri("/api/orders").headers(h -> h.setBearerAuth(token))
                .body(Map.of("customer_name", "Buyer Name", "customer_phone", "123456789", "amount", 1000,
                        "currency", "VND", "payment_method_id", 1))
                .exchange().expectStatus().isEqualTo(502).expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(upstream, "PAYMENT_GATEWAY_ERROR");
    }

    @Test
    void unexpectedServerErrorDoesNotExposeExceptionDetails() {
        String token = memberToken("unexpected");
        JsonNode failure = http.get().uri("/test-only/failure").headers(h -> h.setBearerAuth(token)).exchange()
                .expectStatus().is5xxServerError().expectBody(JsonNode.class).returnResult().getResponseBody();
        assertError(failure, "INTERNAL_SERVER_ERROR");
        assertThat(failure.toString()).doesNotContain("sensitive internal detail", "IllegalStateException", "stack trace");
    }

    private String memberToken(String prefix) {
        String email = prefix + "-" + System.nanoTime() + "@example.test";
        String password = "Example123";
        http.post().uri("/auth/register").body(Map.of("email", email, "full_name", "Test Member", "password", password,
                "confirm_password", password)).exchange().expectStatus().isCreated();
        return http.post().uri("/auth/login").body(Map.of("email", email, "password", password)).exchange()
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody().at("/data/token").asString();
    }

    private String adminToken(String prefix) {
        String email = prefix + "-" + System.nanoTime() + "@example.test";
        String password = "Example123";
        http.post().uri("/auth/register").body(Map.of("email", email, "full_name", "Test Admin", "password", password,
                "confirm_password", password)).exchange().expectStatus().isCreated();
        database.update("update users set role_id = (select id from role where name = 'ADMIN') where email = ?", email);
        return http.post().uri("/auth/login").body(Map.of("email", email, "password", password)).exchange()
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody().at("/data/token").asString();
    }

    private void assertError(JsonNode response, String code) {
        assertThat(response.propertyNames()).containsExactly("error");
        assertThat(response.at("/error/code").asString()).isEqualTo(code);
        assertThat(response.at("/error/message").asString()).isNotBlank();
        if (code.equals("VALIDATION_FAILED")) {
            assertThat(response.at("/error").propertyNames()).containsExactly("code", "message", "fields");
        } else {
            assertThat(response.at("/error").propertyNames()).containsExactly("code", "message");
        }
    }

    @RestController
    static class UnexpectedFailureEndpoint {
        @GetMapping("/test-only/failure")
        void fail() { throw new IllegalStateException("sensitive internal detail"); }
    }

    @Test
    void openApiKeepsSnakeCasePaymentSchemaAndScopedGatewayError() {
        JsonNode api = http.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        JsonNode schemas = api.path("components").path("schemas");
        JsonNode orderRequest = schemas.path("CreateOrderRequest").path("properties");
        JsonNode orderResponse = schemas.path("CreateOrderResponse").path("properties");

        assertThat(orderRequest.has("payment_method_id")).isTrue();
        assertThat(orderRequest.has("paymentMethodId")).isFalse();
        assertThat(orderResponse.has("payment_url")).isTrue();
        assertThat(orderResponse.has("paymentUrl")).isFalse();

        JsonNode createResponses = api.path("paths").path("/api/orders").path("post").path("responses");
        assertThat(createResponses.has("200")).isTrue();
        assertThat(createResponses.has("502")).isTrue();
        assertThat(api.path("paths").path("/auth/login").path("post").path("responses").has("502")).isFalse();
        assertThat(createResponses.path("502").path("content").path("application/json").path("schema").path("$ref").asString()).endsWith("/ApiErrorResponse");
        assertThat(schemas.path("ApiErrorResponse").path("properties").has("error")).isTrue();
        assertThat(schemas.path("ApiResponseCreateOrderResponse").path("properties").has("data")).isTrue();
    }
}
