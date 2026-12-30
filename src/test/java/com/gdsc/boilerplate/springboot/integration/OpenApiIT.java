package com.gdsc.boilerplate.springboot.integration;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///openapi_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "jwt.secretKey=test-only-signing-key-for-integration-tests",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=true"
    })
@AutoConfigureRestTestClient
class OpenApiIT {

    @Autowired
    RestTestClient http;

    @Test
    void documentsAllRoutesWithScopedAuthResponsesAndWireExamples() {
        var result = http.get().uri("/v3/api-docs").exchange().expectStatus().isOk()
            .returnResult(JsonNode.class);
        JsonNode api = requireNonNull(result.getResponseBody(), "Missing OpenAPI document");
        JsonNode paths = api.path("paths");
        JsonNode schemas = api.path("components").path("schemas");

        assertThat(api.path("security").isMissingNode()).isTrue();
        assertRoutesAndSecurity(paths);
        assertAccountOperations(paths);
        assertResponseSchemas(paths, schemas);
        assertRequestExamples(schemas);
    }

    private static void assertRoutesAndSecurity(JsonNode paths) {
        assertThat(paths.propertyNames()).containsExactlyInAnyOrder(
            "/auth/login",
            "/auth/register",
            "/users",
            "/users/cursor",
            "/admin/users/{id}"
        );
        assertThat(paths.properties().stream().mapToInt(entry -> entry.getValue().size()).sum())
            .isEqualTo(7);
        assertThat(paths.path("/auth/login").path("post").path("security").isMissingNode())
            .isTrue();
        assertThat(paths.path("/auth/register").path("post").path("security").isMissingNode())
            .isTrue();
        assertThat(paths.path("/auth/login").path("post").path("responses").has("401")).isTrue();
        assertThat(paths.path("/auth/register").path("post").path("responses").has("409")).isTrue();

        for (String path : new String[] {"/admin/users/{id}", "/users", "/users/cursor"}) {
            for (var operation : paths.path(path).properties()) {
                assertThat(operation.getValue().path("security").isArray()).isTrue();
                for (var response : operation.getValue().path("responses").properties()) {
                    if (response.getKey().matches("4[0-9]{2}")) {
                        assertThat(response.getValue().path("content").toString())
                            .contains("ApiErrorResponse");
                    }
                }
            }
        }
    }

    private static void assertAccountOperations(JsonNode paths) {
        JsonNode admin = paths.path("/admin/users/{id}");
        JsonNode deleteResponses = admin.path("delete").path("responses");
        assertThat(deleteResponses.has("204")).isTrue();
        assertThat(deleteResponses.path("204").has("content")).isFalse();

        JsonNode updateResponses = admin.path("put").path("responses");
        assertThat(updateResponses.has("401")).isTrue();
        assertThat(updateResponses.has("403")).isTrue();
        assertThat(updateResponses.at("/409/description").asString())
            .contains("LAST_ADMIN_REQUIRED");

        JsonNode profile = paths.path("/users").path("put");
        assertThat(profile.path("responses").has("409")).isTrue();
        for (var responses : new JsonNode[] {
            deleteResponses,
            updateResponses,
            profile.path("responses"),
            paths.path("/auth/register").path("post").path("responses")
        }) {
            assertThat(responses.at("/503/description").asString())
                .contains("ACCOUNT_LOCK_UNAVAILABLE");
            assertThat(responses.at("/503/content").toString()).contains("ApiErrorResponse");
        }
        assertThat(profile.path("operationId").asString()).isEqualTo("updateUser");
        assertThat(
            profile.path("requestBody").path("content").path("application/json")
                .path("schema").path("$ref").asString()
        )
            .isEqualTo("#/components/schemas/UserUpdateInformationRequest");
        assertThat(paths.path("/users").path("get").path("operationId").asString())
            .isEqualTo("filterUser");
        assertThat(admin.path("put").path("operationId").asString())
            .isEqualTo("updateUser_1");
    }

    private static void assertResponseSchemas(JsonNode paths, JsonNode schemas) {
        assertThat(schemas.path("ApiErrorResponse").path("properties").has("error")).isTrue();
        assertThat(schemas.path("ApiResponseLoginResponse").path("properties").has("data"))
            .isTrue();

        assertResponseSchema(paths, "/auth/login", "post", "200", "ApiResponseLoginResponse");
        assertResponseSchema(
            paths,
            "/auth/register",
            "post",
            "201",
            "ApiResponseRegistrationResponse"
        );
        assertResponseSchema(
            paths,
            "/admin/users/{id}",
            "put",
            "200",
            "ApiResponseUpdateUserResponse"
        );
        assertResponseSchema(paths, "/users", "get", "200", "ApiResponsePageDtoUserInfoResponse");
        assertResponseSchema(
            paths,
            "/users/cursor",
            "get",
            "200",
            "ApiResponseAccountCursorResponse"
        );
        assertThat(schemas.path("AccountCursorResponse").path("properties").propertyNames())
            .containsExactlyInAnyOrder("items", "next_after_id");
        assertResponseSchema(paths, "/users", "put", "200", "ApiResponseUpdateUserResponse");
    }

    private static void assertRequestExamples(JsonNode schemas) {
        assertThat(
            schemas.path("LoginRequest").path("properties").path("email").path("example")
                .asString()
        ).isEqualTo("jane.doe@example.com");

        JsonNode registration = schemas.path("RegistrationRequest").path("properties");
        assertThat(registration.propertyNames())
            .containsExactlyInAnyOrder("full_name", "email", "password", "confirm_password");
        assertThat(registration.path("full_name").path("example").asString()).isEqualTo("Jane Doe");
        assertThat(registration.path("password").path("example").asString()).isEqualTo("Password1");

        assertThat(schemas.path("UpdateUserRequest").path("properties").propertyNames())
            .containsExactlyInAnyOrder("full_name", "email", "role_id");
    }

    private static void assertResponseSchema(
        JsonNode paths,
        String path,
        String method,
        String status,
        String schema
    ) {
        assertThat(
            paths.path(path).path(method).path("responses").path(status).path("content")
                .path("application/json").path("schema").path("$ref").asString()
        )
            .endsWith("/" + schema);
    }
}
