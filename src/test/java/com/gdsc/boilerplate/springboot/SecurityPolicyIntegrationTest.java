package com.gdsc.boilerplate.springboot;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import com.gdsc.boilerplate.springboot.security.jwt.JwtTokenManager;

import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///security_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "jwt.secretKey=test-only-signing-key-for-integration-tests",
        "jwt.issuer=",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=true"
})
@AutoConfigureRestTestClient
class SecurityPolicyIntegrationTest {
    private static final String PASSWORD = "Example123";

    @Autowired RestTestClient http;
    @Autowired JdbcTemplate database;
    @Autowired JwtTokenManager jwtTokenManager;

    @Test
    void userListingAndAdminRoutesRequireAdminAndPaymentsAreDisabledByDefault() {
        String member = createAndLogin("policy-member");
        String adminEmail = "policy-admin-" + System.nanoTime() + "@example.test";
        create(adminEmail);
        database.update("update users set role_id = (select id from role where name = 'ADMIN') where email = ?", adminEmail);
        String admin = login(adminEmail);

        http.get().uri("/users").exchange().expectStatus().isUnauthorized();
        http.get().uri("/users").headers(h -> h.setBearerAuth(member)).exchange().expectStatus().isForbidden();
        http.get().uri("/users").headers(h -> h.setBearerAuth(admin)).exchange().expectStatus().isOk();
        http.delete().uri("/admin/users/999999").headers(h -> h.setBearerAuth(member)).exchange().expectStatus().isForbidden();
        http.get().uri("/api/orders/payments/1/capture").exchange().expectStatus().isUnauthorized();
        http.get().uri("/api/orders/payments/1/capture").headers(h -> h.setBearerAuth(member)).exchange().expectStatus().isNotFound();
        http.post().uri("/api/orders").body(Map.of("customer_name", "Buyer Name", "customer_phone", "123456789", "amount", 10,
                "currency", "VND", "payment_method_id", 1)).exchange().expectStatus().isUnauthorized();
        http.post().uri("/api/orders").headers(h -> h.setBearerAuth(member)).body(Map.of(
                "customer_name", "Buyer Name", "customer_phone", "123456789", "amount", 10,
                "currency", "VND", "payment_method_id", 1)).exchange().expectStatus().isNotFound();
        http.get().uri("/not-a-route").exchange().expectStatus().isUnauthorized();
        http.get().uri("/not-a-route").headers(h -> h.setBearerAuth(member)).exchange().expectStatus().isNotFound();
    }

    @Test
    void onlyHealthIsPublicAndSwaggerToggleEnablesApiAndUiTogether() {
        http.get().uri("/actuator/health").exchange().expectStatus().isOk();
        http.get().uri("/actuator/env").headers(h -> h.setBearerAuth(createAndLogin("health-check"))).exchange().expectStatus().isNotFound();
        JsonNode api = http.get().uri("/v3/api-docs").exchange().expectStatus().isOk()
                .expectBody(JsonNode.class).returnResult().getResponseBody();
        assertThat(api.path("paths").propertyNames()).noneMatch(path -> path.startsWith("/api/orders"));
        http.get().uri("/api-docs").exchange().expectStatus().is3xxRedirection();
    }

    @Test
    void acceptsLegacyNoIssuerTokenSignedWithSameKeyAndRejectsInvalidClaims() {
        String email = "legacy-" + System.nanoTime() + "@example.test";
        create(email);
        long id = database.queryForObject("select id from users where email = ?", Long.class, email);
        String legacy = JWT.create().withSubject(Long.toString(id)).withIssuedAt(new Date())
                .withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
                .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        assertThat(jwtTokenManager.getUserIdFromToken(legacy)).isEqualTo(id);
        http.get().uri("/users").headers(h -> h.setBearerAuth(legacy)).exchange().expectStatus().isForbidden();

        String absentSubject = JWT.create().withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
                .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        String absentExpiry = JWT.create().withSubject(Long.toString(id))
                .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        String wrongKey = JWT.create().withSubject(Long.toString(id)).withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
                .sign(Algorithm.HMAC256("wrong-test-key"));
        String wrongIssuer = JWT.create().withSubject(Long.toString(id)).withIssuer("unexpected-issuer")
                .withExpiresAt(new Date(System.currentTimeMillis() + 60_000))
                .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        String expired = JWT.create().withSubject(Long.toString(id)).withExpiresAt(new Date(System.currentTimeMillis() - 60_000))
                .sign(Algorithm.HMAC256("test-only-signing-key-for-integration-tests"));
        for (String token : new String[]{absentSubject, absentExpiry, wrongKey, wrongIssuer, expired, "not.a.jwt"}) {
            JsonNode error = http.get().uri("/users").headers(h -> h.setBearerAuth(token)).exchange()
                    .expectStatus().isUnauthorized().expectBody(JsonNode.class).returnResult().getResponseBody();
            assertThat(error.at("/error/code").asString()).isEqualTo("UNAUTHORIZED");
        }
    }

    @Test
    void deletedUserTokenIsUnauthorized() {
        String token = createAndLogin("deleted");
        database.update("delete from users where id = ?", Long.parseLong(JWT.decode(token).getSubject()));
        http.get().uri("/users").headers(h -> h.setBearerAuth(token)).exchange().expectStatus().isUnauthorized();
    }

    private void create(String email) {
        http.post().uri("/auth/register").body(Map.of("email", email, "full_name", "Test Member",
                "password", PASSWORD, "confirm_password", PASSWORD)).exchange().expectStatus().isCreated();
    }

    private String createAndLogin(String prefix) {
        String email = prefix + "-" + System.nanoTime() + "@example.test";
        create(email);
        return login(email);
    }

    private String login(String email) {
        return http.post().uri("/auth/login").body(Map.of("email", email, "password", PASSWORD)).exchange()
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody().at("/data/token").asString();
    }
}
