package com.gdsc.boilerplate.springboot.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

@TestPropertySource(
    properties = {
        "test.database=swagger_disabled_test",
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false"
    })
class SwaggerDisabledIT extends PostgresIntegrationTest {

    @Autowired
    RestTestClient http;

    @Test
    void disablingDocsDisablesBothUiAndApi() {
        http.get().uri("/v3/api-docs").exchange().expectStatus().isNotFound();
        http.get().uri("/api-docs").exchange().expectStatus().isNotFound();
    }
}
