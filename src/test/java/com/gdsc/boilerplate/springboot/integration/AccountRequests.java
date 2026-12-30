package com.gdsc.boilerplate.springboot.integration;

import static java.util.Objects.requireNonNull;

import java.util.Map;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;

final class AccountRequests {

    private AccountRequests() {
    }

    static JsonNode jsonBody(EntityExchangeResult<JsonNode> result) {
        return requireNonNull(
            result.getResponseBody(),
            () -> "Missing JSON body for " + result.getMethod() + " " + result.getUrl().getPath()
        );
    }

    static Map<String, String> registration(String email, String fullName, String password) {
        return Map.ofEntries(
            Map.entry("email", email),
            Map.entry("full_name", fullName),
            Map.entry("password", password),
            Map.entry("confirm_password", password)
        );
    }

    static Map<String, String> login(String email, String password) {
        return Map.of("email", email, "password", password);
    }

    static JsonNode register(RestTestClient http, Map<String, String> registration) {
        var result = http.post().uri("/auth/register").body(registration)
            .exchange().expectStatus().isCreated().returnResult(JsonNode.class);
        return jsonBody(result);
    }

    static String loginToken(RestTestClient http, String email, String password) {
        var result = http.post().uri("/auth/login").body(login(email, password))
            .exchange().expectStatus().isOk().returnResult(JsonNode.class);
        return jsonBody(result)
            .requiredAt("/data/token").asString();
    }
}
