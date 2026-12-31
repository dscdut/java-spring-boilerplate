package com.gdsc.boilerplate.springboot.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.client.RestTestClient;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///swagger_disabled_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "jwt.secretKey=test-only-signing-key-for-integration-tests",
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false"
    })
@AutoConfigureRestTestClient
class SwaggerDisabledIT {

    @Autowired
    RestTestClient http;

    @Test
    void disablingDocsDisablesBothUiAndApi() {
        http.get().uri("/v3/api-docs").exchange().expectStatus().isNotFound();
        http.get().uri("/api-docs").exchange().expectStatus().isNotFound();
    }
}
