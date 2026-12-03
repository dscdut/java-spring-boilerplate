package com.gdsc.boilerplate.springboot;

import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.client.RestTestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///openapi_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "jwt.secretKey=test-only-signing-key-for-integration-tests",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=true",
        "payment.momo.enabled=true",
        "payment.momo.partner-code=test-only",
        "payment.momo.access-key=test-only",
        "payment.momo.secret-key=test-only",
        "payment.momo.base-url=https://example.invalid",
        "payment.momo.return-url=https://example.invalid/return",
        "payment.momo.notify-url=https://example.invalid/notify"
})
@AutoConfigureRestTestClient
class OpenApiIntegrationTest {
    @Autowired RestTestClient http;

    @Test
    void documentsAllRoutesWithScopedAuthResponsesAndWireExamples() {
        JsonNode api = http.get().uri("/v3/api-docs").exchange().expectStatus().isOk()
                .expectBody(JsonNode.class).returnResult().getResponseBody();
        JsonNode paths = api.path("paths");

        assertThat(paths.size()).isEqualTo(6);
        assertThat(api.path("security").isMissingNode()).isTrue();
        assertThat(paths.properties().stream().mapToInt(entry -> entry.getValue().size()).sum()).isEqualTo(9);
        assertThat(paths.path("/auth/login").path("post").path("security").isMissingNode()).isTrue();
        assertThat(paths.path("/auth/register").path("post").path("security").isMissingNode()).isTrue();
        assertThat(paths.path("/auth/login").path("post").path("responses").has("401")).isTrue();
        assertThat(paths.path("/auth/register").path("post").path("responses").has("409")).isTrue();
        for (String path : new String[]{"/admin/users/{id}", "/users", "/api/orders", "/api/orders/payments/{orderId}/capture"}) {
            paths.path(path).properties().forEach(method -> assertThat(method.getValue().path("security").isArray()).isTrue());
        }
        assertThat(paths.path("/admin/users/{id}").path("delete").path("responses").has("204")).isTrue();
        assertThat(paths.path("/admin/users/{id}").path("delete").path("responses").path("204").has("content")).isFalse();
        assertThat(paths.path("/admin/users/{id}").path("put").path("responses").has("401")).isTrue();
        assertThat(paths.path("/admin/users/{id}").path("put").path("responses").has("403")).isTrue();
        assertThat(paths.path("/admin/users/{id}").path("put").path("responses").has("409")).isTrue();
        assertThat(paths.path("/users").path("put").path("responses").has("409")).isTrue();
        assertThat(paths.path("/api/orders").path("post").path("responses").has("502")).isTrue();
        assertThat(paths.path("/api/orders/payments/{orderId}/capture").path("put").path("responses").has("502")).isTrue();
        assertThat(paths.path("/api/orders/payments/{orderId}/capture").path("get").path("responses").has("502")).isFalse();
        JsonNode schemas = api.path("components").path("schemas");
        assertThat(schemas.path("ApiErrorResponse").path("properties").has("error")).isTrue();
        assertThat(schemas.path("ApiResponseLoginResponse").path("properties").has("data")).isTrue();
        assertThat(schemas.path("ApiResponseCreateOrderResponse").path("properties").has("data")).isTrue();
        assertResponseSchema(paths, "/auth/login", "post", "200", "ApiResponseLoginResponse");
        assertResponseSchema(paths, "/auth/register", "post", "201", "ApiResponseRegistrationResponse");
        assertResponseSchema(paths, "/admin/users/{id}", "put", "200", "ApiResponseUpdateUserResponse");
        assertResponseSchema(paths, "/users", "get", "200", "ApiResponsePageDtoUserInfoResponse");
        assertResponseSchema(paths, "/users", "put", "200", "ApiResponseUpdateUserResponse");
        assertResponseSchema(paths, "/api/orders", "post", "200", "ApiResponseCreateOrderResponse");
        assertResponseSchema(paths, "/api/orders/payments/{orderId}/capture", "put", "200", "ApiResponsePaymentStatusResponse");
        assertResponseSchema(paths, "/api/orders/payments/{orderId}/capture", "get", "200", "ApiResponseOrderInfoResponse");
        for (String path : new String[]{"/admin/users/{id}", "/users", "/api/orders", "/api/orders/payments/{orderId}/capture"}) {
            for (var operation : paths.path(path).properties()) {
                for (var response : operation.getValue().path("responses").properties()) {
                    if (response.getKey().matches("4[0-9]{2}|502")) {
                        assertThat(response.getValue().path("content").toString()).contains("ApiErrorResponse");
                    }
                }
            }
        }
        assertThat(schemas.path("LoginRequest").path("properties").path("email").path("example").asString()).isEqualTo("jane.doe@example.com");
        assertThat(schemas.path("RegistrationRequest").path("properties").path("full_name").path("example").asString()).isEqualTo("Jane Doe");
        assertThat(schemas.path("RegistrationRequest").path("properties").path("password").path("example").asString()).isEqualTo("Password1");
    }

    private static void assertResponseSchema(JsonNode paths, String path, String method, String status, String schema) {
        assertThat(paths.path(path).path(method).path("responses").path(status).path("content")
                .path("application/json").path("schema").path("$ref").asString())
                .endsWith("/" + schema);
    }
}
