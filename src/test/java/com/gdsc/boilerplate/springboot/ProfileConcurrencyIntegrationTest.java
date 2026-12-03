package com.gdsc.boilerplate.springboot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;
import javax.sql.DataSource;
import java.sql.Connection;
import tools.jackson.databind.JsonNode;

import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///profiles_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test", "spring.datasource.password=test",
        "jwt.secretKey=test-only-signing-key-for-integration-tests"
})
@AutoConfigureRestTestClient
class ProfileConcurrencyIntegrationTest {
    @Autowired RestTestClient http;
    @Autowired JdbcTemplate database;
    @Autowired DataSource dataSource;

    @Test
    void membersAndAdminsCanKeepTheirEmailAndConcurrentProfileUpdatesHaveOneOwner() throws Exception {
        String password = "Example123";
        long memberId = register("profile-member@example.test", password);
        String memberToken = login("profile-member@example.test", password);
        String originalHash = database.queryForObject("select password from users where id = ?", String.class, memberId);
        http.put().uri("/users").headers(h -> h.setBearerAuth(memberToken))
                .body(Map.of("email", "profile-member@example.test", "full_name", "Member Updated"))
                .exchange().expectStatus().isOk();
        assertThat(database.queryForObject("select password from users where id = ?", String.class, memberId)).isEqualTo(originalHash);
        assertThat(database.queryForObject("select name from role r join users u on u.role_id = r.id where u.id = ?", String.class, memberId)).isEqualTo("MEMBER");

        http.put().uri("/users").headers(h -> h.setBearerAuth(memberToken))
                .body(Map.of("email", "member-new@example.test", "full_name", "Member Updated"))
                .exchange().expectStatus().isOk();
        long replacementId = register("profile-member@example.test", password);
        http.put().uri("/users").headers(h -> h.setBearerAuth(memberToken))
                .body(Map.of("email", "member-new@example.test", "full_name", "Member Updated Again"))
                .exchange().expectStatus().isOk();
        assertThat(database.queryForObject("select id from users where email = ?", Long.class, "member-new@example.test")).isEqualTo(memberId);
        assertThat(replacementId).isNotEqualTo(memberId);
        assertThat(database.queryForObject("select password from users where id = ?", String.class, memberId)).isEqualTo(originalHash);

        long adminId = register("profile-admin@example.test", password);
        database.update("update users set role_id = (select id from role where name = 'ADMIN') where id = ?", adminId);
        String adminToken = login("profile-admin@example.test", password);
        http.put().uri("/admin/users/{id}", adminId).headers(h -> h.setBearerAuth(adminToken))
                .body(Map.of("email", "profile-admin@example.test", "full_name", "Admin Updated", "role_id", database.queryForObject("select id from role where name = 'ADMIN'", Long.class)))
                .exchange().expectStatus().isOk();
        assertThat(database.queryForObject("select name from role r join users u on u.role_id = r.id where u.id = ?", String.class, adminId)).isEqualTo("ADMIN");

        register("race-one@example.test", password);
        register("race-two@example.test", password);
        String tokenOne = login("race-one@example.test", password);
        String tokenTwo = login("race-two@example.test", password);
        try (var pool = Executors.newFixedThreadPool(2); Connection lock = dataSource.getConnection()) {
            lock.setAutoCommit(false);
            try (var statement = lock.createStatement()) {
                statement.execute("lock table users in share mode");
            }
            var first = pool.submit(() -> updateProfile(tokenOne));
            var second = pool.submit(() -> updateProfile(tokenTwo));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (database.queryForObject("select count(*) from pg_locks where relation = 'users'::regclass and mode = 'RowExclusiveLock' and not granted", Long.class) < 2
                    && System.nanoTime() < deadline) Thread.sleep(20);
            assertThat(database.queryForObject("select count(*) from pg_locks where relation = 'users'::regclass and mode = 'RowExclusiveLock' and not granted", Long.class)).isEqualTo(2);
            lock.commit();
            int a = first.get();
            int b = second.get();
            assertThat(java.util.List.of(a, b)).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(database.queryForObject("select count(*) from users where email = ?", Long.class, "shared-profile@example.test")).isEqualTo(1);
    }

    private int updateProfile(String token) {
        return http.put().uri("/users").headers(h -> h.setBearerAuth(token))
                .body(Map.of("email", "shared-profile@example.test", "full_name", "Race Winner"))
                .exchange().expectBody(JsonNode.class).returnResult().getStatus().value();
    }

    private long register(String email, String password) {
        JsonNode response = http.post().uri("/auth/register").body(Map.of("email", email, "full_name", "Profile User",
                "password", password, "confirm_password", password)).exchange().expectStatus().isCreated()
                .expectBody(JsonNode.class).returnResult().getResponseBody();
        return response.at("/data/id").longValue();
    }

    private String login(String email, String password) {
        return http.post().uri("/auth/login").body(Map.of("email", email, "password", password)).exchange()
                .expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody().at("/data/token").asString();
    }
}
