package com.gdsc.boilerplate.springboot.integration;

import static java.util.Objects.requireNonNull;

import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.datasource.url=jdbc:tc:postgresql:${test.postgres.tag}:///${test.database}",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "jwt.secretKey=test-only-signing-key-for-integration-tests"
    })
@AutoConfigureRestTestClient
abstract class PostgresIntegrationTest {

    @DynamicPropertySource
    static void postgresImage(DynamicPropertyRegistry registry) {
        var compose = new YamlPropertiesFactoryBean();
        compose.setResources(new ClassPathResource("docker-compose.yml"));
        var image = requireNonNull(compose.getObject()).getProperty("services.db.image");
        var postgres = DockerImageName.parse(requireNonNull(image, "Missing services.db.image"));
        postgres.assertCompatibleWith(DockerImageName.parse("postgres"));
        registry.add("test.postgres.tag", postgres::getVersionPart);
    }
}
