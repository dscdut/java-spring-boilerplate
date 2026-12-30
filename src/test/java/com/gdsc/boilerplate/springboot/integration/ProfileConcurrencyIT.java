package com.gdsc.boilerplate.springboot.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.gdsc.boilerplate.springboot.iam.application.usecase.AccountAdminUseCase;
import com.gdsc.boilerplate.springboot.iam.application.usecase.ProfileUseCase;
import com.gdsc.boilerplate.springboot.iam.domain.exception.WriteConflictException;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import jakarta.persistence.EntityManager;
import java.sql.Connection;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///profiles_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "jwt.secretKey=test-only-signing-key-for-integration-tests",
        // One lock holder, three writers and one observer of pg_locks.
        "DB_POOL_SIZE=5",
        "DB_CONNECTION_TIMEOUT_MS=6000",
        "DB_STATEMENT_TIMEOUT=12s",
        "DB_LOCK_TIMEOUT=2s"
    })
@AutoConfigureRestTestClient
@Sql(statements = "delete from users", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProfileConcurrencyIT {

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcTemplate database;

    @Autowired
    DataSource dataSource;

    @Autowired
    AccountAdminUseCase adminAccounts;

    @Autowired
    ProfileUseCase profiles;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    EntityManager entityManager;

    @Test
    void memberCanKeepOrChangeEmailWithoutChangingRoleOrPassword() {
        String password = "Example123";
        long memberId = register("profile-member@example.test", password);
        String memberToken = login("profile-member@example.test", password);
        String originalHash =
            database.queryForObject(
                "select password from users where id = ?",
                String.class,
                memberId
            );
        JsonNode profileResponse =
            http.put()
                .uri("/users")
                .headers(h -> h.setBearerAuth(memberToken))
                .body(
                    Map.of(
                        "email",
                        "profile-member@example.test",
                        "full_name",
                        "Member Updated",
                        "id",
                        memberId + 100,
                        "role_id",
                        database.queryForObject(
                            "select id from role where name = 'ADMIN'",
                            Long.class
                        ),
                        "password",
                        "attacker-controlled-password"
                    )
                )
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(JsonNode.class)
                .returnResult()
                .getResponseBody();

        assertThat(profileResponse.at("/data/id").longValue()).isEqualTo(memberId);
        assertThat(profileResponse.at("/data/full_name").asString()).isEqualTo("Member Updated");
        assertThat(profileResponse.at("/data/email").asString())
            .isEqualTo("profile-member@example.test");
        assertThat(profileResponse.at("/data/role/name").asString()).isEqualTo("MEMBER");
        assertThat(
            database.queryForObject(
                "select password from users where id = ?",
                String.class,
                memberId
            )
        )
            .isEqualTo(originalHash);
        assertThat(
            database.queryForObject(
                "select name from role r join users u on u.role_id = r.id where"
                    + " u.id = ?",
                String.class,
                memberId
            )
        )
            .isEqualTo("MEMBER");

        http.put()
            .uri("/users")
            .headers(h -> h.setBearerAuth(memberToken))
            .body(Map.of("email", "member-new@example.test", "full_name", "Member Updated"))
            .exchange()
            .expectStatus()
            .isOk();
        long replacementId = register("profile-member@example.test", password);
        http.put()
            .uri("/users")
            .headers(h -> h.setBearerAuth(memberToken))
            .body(
                Map.of(
                    "email",
                    "member-new@example.test",
                    "full_name",
                    "Member Updated Again"
                )
            )
            .exchange()
            .expectStatus()
            .isOk();
        assertThat(
            database.queryForObject(
                "select id from users where email = ?",
                Long.class,
                "member-new@example.test"
            )
        )
            .isEqualTo(memberId);
        assertThat(replacementId).isNotEqualTo(memberId);
        assertThat(
            database.queryForObject(
                "select password from users where id = ?",
                String.class,
                memberId
            )
        )
            .isEqualTo(originalHash);
    }

    @Test
    void adminCanKeepEmailAndRole() {
        String password = "Example123";
        long adminId = register("profile-admin@example.test", password);
        long adminRole = roleId("ADMIN");
        database.update("update users set role_id = ? where id = ?", adminRole, adminId);
        String adminToken = login("profile-admin@example.test", password);
        http.put()
            .uri("/admin/users/{id}", adminId)
            .headers(h -> h.setBearerAuth(adminToken))
            .body(
                Map.of(
                    "email",
                    "profile-admin@example.test",
                    "full_name",
                    "Admin Updated",
                    "role_id",
                    adminRole
                )
            )
            .exchange()
            .expectStatus()
            .isOk();
        assertThat(
            database.queryForObject(
                "select name from role r join users u on u.role_id = r.id where"
                    + " u.id = ?",
                String.class,
                adminId
            )
        )
            .isEqualTo("ADMIN");
    }

    @Test
    void concurrentDemotionsPreserveTheLastAdmin() throws Exception {
        long memberRole = roleId("MEMBER");
        String firstEmail = "first-admin@example.test";
        String secondEmail = "second-admin@example.test";
        long first = register(firstEmail, "Example123");
        long second = register(secondEmail, "Example123");
        long adminRole = roleId("ADMIN");
        database
            .update("update users set role_id = ? where id in (?, ?)", adminRole, first, second);
        String token = login(secondEmail, "Example123");

        runOverlapping(
            () -> adminAccounts.update(first, "Profile User", firstEmail, memberRole),
            () -> demote(second, token, memberRole).expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.error.code").isEqualTo("LAST_ADMIN_REQUIRED")
        );

        assertThat(
            database.queryForList("select id from users where role_id = ?", Long.class, adminRole)
        )
            .containsExactly(second);
        assertUnchangedAdmin(second, secondEmail, adminRole);
    }

    @Test
    void demoteAdmin_roleLockTimesOut_returnsUnavailableAndRollsBack() {
        String email = "locked-admin@example.test";
        String token = createAdminToken(email);
        long id =
            database.queryForObject("select id from users where email = ?", Long.class, email);
        long adminRole = roleId("ADMIN");
        long memberRole = roleId("MEMBER");

        transactions.executeWithoutResult(status -> {
            database.queryForObject(
                "select id from role where id = ? for update",
                Long.class,
                adminRole
            );
            demote(id, token, memberRole).expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.error.code").isEqualTo("ACCOUNT_LOCK_UNAVAILABLE");
        });

        assertUnchangedAdmin(id, email, adminRole);
    }

    private RestTestClient.ResponseSpec demote(long id, String token, long memberRole) {
        return http.put().uri("/admin/users/{id}", id)
            .headers(h -> h.setBearerAuth(token))
            .body(
                Map.of(
                    "full_name",
                    "Edited Admin",
                    "email",
                    "renamed-admin@example.test",
                    "role_id",
                    memberRole
                )
            )
            .exchange();
    }

    private void assertUnchangedAdmin(long id, String email, long adminRole) {
        assertThat(
            database.queryForMap("select fullname, email, role_id from users where id = ?", id)
        )
            .containsEntry("fullname", "Profile User")
            .containsEntry("email", email)
            .containsEntry("role_id", adminRole);
    }

    @Test
    void concurrentProfileUpdatesHaveOneEmailOwner() throws Exception {
        String password = "Example123";
        register("race-one@example.test", password);
        register("race-two@example.test", password);
        String tokenOne = login("race-one@example.test", password);
        String tokenTwo = login("race-two@example.test", password);
        try (var pool = Executors.newFixedThreadPool(2);
            Connection lock = dataSource.getConnection()) {
            lock.setAutoCommit(false);
            try (var statement = lock.createStatement()) {
                statement.execute("lock table users in share mode");
            }
            var first = pool.submit(() -> updateProfile(tokenOne));
            var second = pool.submit(() -> updateProfile(tokenTwo));
            awaitBlockedWriters(2);
            lock.commit();
            int a = first.get();
            int b = second.get();
            assertThat(java.util.List.of(a, b)).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(
            database.queryForObject(
                "select count(*) from users where email = ?",
                Long.class,
                "shared-profile@example.test"
            )
        )
            .isEqualTo(1);
    }

    @Test
    void updateProfile_concurrentRoleChange_preservesNewRole() throws Exception {
        String email = "role-change@example.test";
        long id = register(email, "Example123");
        String token = login(email, "Example123");

        long roleId = roleId("ADMIN");
        runOverlapping(
            () -> adminAccounts.update(id, "Profile User", email, roleId),
            () -> http.put()
                .uri("/users")
                .headers(h -> h.setBearerAuth(token))
                .body(Map.of("full_name", "Edited Member", "email", email))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.data.role.name")
                .isEqualTo("ADMIN")
        );
        assertThat(
            database.queryForMap(
                """
                    select u.fullname, r.name as role
                    from users u join role r on u.role_id = r.id
                    where u.id = ?
                    """,
                id
            )
        )
            .containsEntry("fullname", "Edited Member")
            .containsEntry("role", "ADMIN");
    }

    @ParameterizedTest
    @ValueSource(strings = {"full_name", "email"})
    void updateProfile_sameFieldChangedConcurrently_returnsConflictAndRollsBack(
        String field
    ) throws Exception {
        String email = "overlap-" + field + "@example.test";
        long id = register(email, "Example123");
        String token = login(email, "Example123");
        String savedName = field.equals("full_name") ? "First Edit" : "Profile User";
        String savedEmail = field.equals("email") ? "first-edit@example.test" : email;

        runOverlapping(
            () -> profiles.updateProfile(id, savedName, savedEmail),
            () -> http.put()
                .uri("/users")
                .headers(h -> h.setBearerAuth(token))
                .body(
                    Map.of(
                        "full_name",
                        "Second Edit",
                        "email",
                        "second-" + email
                    )
                )
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.error.code")
                .isEqualTo("ACCOUNT_WRITE_CONFLICT")
        );

        assertThat(database.queryForMap("select fullname, email from users where id = ?", id))
            .containsEntry("fullname", savedName)
            .containsEntry("email", savedEmail);
    }

    @Test
    void updateProfile_concurrentChangesToDifferentFields_preservesBoth() throws Exception {
        String email = "independent-fields@example.test";
        String newEmail = "renamed-" + email;
        long id = register(email, "Example123");
        String token = login(email, "Example123");

        runOverlapping(
            () -> profiles.updateProfile(id, "New Name", email),
            () -> http.put()
                .uri("/users")
                .headers(h -> h.setBearerAuth(token))
                .body(Map.of("full_name", "Profile User", "email", newEmail))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.data.full_name")
                .isEqualTo("New Name")
                .jsonPath("$.data.email")
                .isEqualTo(newEmail)
        );

        assertThat(database.queryForMap("select fullname, email from users where id = ?", id))
            .containsEntry("fullname", "New Name")
            .containsEntry("email", newEmail);
    }

    @Test
    void deleteAccount_promotionCommitsFirst_preservesAdminAndReturnsForbidden() throws Exception {
        String email = "promoted-target@example.test";
        long id = register(email, "Example123");
        String actor = createAdminToken("delete-actor@example.test");
        long roleId = roleId("ADMIN");

        runOverlapping(
            () -> adminAccounts.update(id, "Promoted Member", email, roleId),
            () -> http.delete()
                .uri("/admin/users/{id}", id)
                .headers(h -> h.setBearerAuth(actor))
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.error.code")
                .isEqualTo("FORBIDDEN")
        );

        assertThat(
            database.queryForObject(
                "select role_id from users where id = ?",
                Long.class,
                id
            )
        )
            .isEqualTo(roleId);
    }

    @Test
    void unchangedProfileConflictsWhenAccountWasDeletedAfterLoading() {
        String email = "deleted-unchanged@example.test";
        long id = register(email, "Example123");

        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> {
            User user = entityManager.find(User.class, id);
            CompletableFuture.runAsync(() -> adminAccounts.delete(id)).join();
            profiles.updateProfile(id, user.getFullname(), user.getEmail());
        })).isInstanceOf(WriteConflictException.class);
    }

    @Test
    void promoteAccount_deletionCommitsFirst_rejectsInFlightUpdate() throws Exception {
        String email = "deleted-target@example.test";
        long id = register(email, "Example123");
        String actor = createAdminToken("promotion-actor@example.test");
        long roleId = roleId("ADMIN");

        runOverlapping(
            () -> adminAccounts.delete(id),
            () -> http.put()
                .uri("/admin/users/{id}", id)
                .headers(h -> h.setBearerAuth(actor))
                .body(
                    Map.of(
                        "full_name",
                        "Promoted Member",
                        "email",
                        email,
                        "role_id",
                        roleId
                    )
                )
                .exchange()
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.error.code")
                .isEqualTo("ACCOUNT_WRITE_CONFLICT")
        );

        assertThat(
            database.queryForObject(
                "select count(*) from users where id = ?",
                Long.class,
                id
            )
        )
            .isZero();
        http.put()
            .uri("/admin/users/{id}", id)
            .headers(h -> h.setBearerAuth(actor))
            .body(Map.of("full_name", "Promoted Member", "email", email, "role_id", roleId))
            .exchange()
            .expectStatus()
            .isNotFound().expectBody().jsonPath("$.error.code").isEqualTo("NOT_FOUND");
    }

    private void awaitBlockedWriters(long count) {
        String sql =
            """
                select count(*) from pg_locks
                where relation = 'users'::regclass
                  and mode = 'RowExclusiveLock' and not granted
                """;

        await().atMost(10, TimeUnit.SECONDS)
            .untilAsserted(
                () -> assertThat(database.queryForObject(sql, Long.class)).isEqualTo(count)
            );
    }

    private void runOverlapping(Runnable firstWrite, Runnable concurrentRequest) throws Exception {
        try (var pool = Executors.newSingleThreadExecutor()) {
            var response =
                transactions.execute(status -> {
                    int writerPid =
                        database.queryForObject("select pg_backend_pid()", Integer.class);
                    firstWrite.run();
                    entityManager.flush();
                    var pending = pool.submit(concurrentRequest);
                    // Wait until the HTTP request is blocked on this transaction before
                    // committing.
                    await().atMost(10, TimeUnit.SECONDS)
                        .until(
                            () -> database.queryForObject(
                                """
                                    select exists(select 1 from pg_locks
                                        where not granted
                                          and ? = any(pg_blocking_pids(pid)))
                                    """,
                                Boolean.class,
                                writerPid
                            )
                        );
                    return pending;
                });
            response.get(10, TimeUnit.SECONDS);
        }
    }

    private long roleId(String name) {
        return database.queryForObject("select id from role where name = ?", Long.class, name);
    }

    private String createAdminToken(String email) {
        long id = register(email, "Example123");
        database.update("update users set role_id = ? where id = ?", roleId("ADMIN"), id);
        return login(email, "Example123");
    }

    @Test
    void registrationProfileAndAdminWritesShareTheUniqueEmailConstraint() throws Exception {
        String password = "Example123";
        long memberId = register("cross-path-member@example.test", password);
        String memberToken = login("cross-path-member@example.test", password);
        long adminId = register("cross-path-admin@example.test", password);
        long adminRoleId = roleId("ADMIN");
        database.update("update users set role_id = ? where id = ?", adminRoleId, adminId);
        String adminToken = login("cross-path-admin@example.test", password);
        String contestedEmail = "cross-path-shared@example.test";

        try (var pool = Executors.newFixedThreadPool(3);
            Connection lock = dataSource.getConnection()) {
            lock.setAutoCommit(false);
            try (var statement = lock.createStatement()) {
                statement.execute("lock table users in share mode");
            }
            var profile = pool.submit(() -> updateProfile(memberToken, contestedEmail));
            var admin =
                pool.submit(
                    () -> updateAdmin(adminToken, adminId, contestedEmail, adminRoleId)
                );
            var registration = pool.submit(() -> registerStatus(contestedEmail, password));

            awaitBlockedWriters(3);
            lock.commit();

            var statuses =
                java.util.List.of(
                    profile.get(10, TimeUnit.SECONDS),
                    admin.get(10, TimeUnit.SECONDS),
                    registration.get(10, TimeUnit.SECONDS)
                );
            assertThat(statuses.stream().filter(status -> status == 200 || status == 201).count())
                .isOne();
            assertThat(statuses.stream().filter(status -> status == 409).count()).isEqualTo(2);
        }

        assertThat(
            database.queryForObject(
                "select count(*) from users where email = ?",
                Long.class,
                contestedEmail
            )
        )
            .isOne();
        assertThat(
            database.queryForObject(
                "select count(*) from users where id in (?, ?)",
                Long.class,
                memberId,
                adminId
            )
        )
            .isEqualTo(2);
    }

    private int updateProfile(String token) {
        return updateProfile(token, "shared-profile@example.test");
    }

    private int updateProfile(String token, String email) {
        return emailWriteStatus(
            http.put()
                .uri("/users")
                .headers(h -> h.setBearerAuth(token))
                .body(Map.of("email", email, "full_name", "Race Winner"))
                .exchange()
        );
    }

    private int updateAdmin(String token, long id, String email, long roleId) {
        return emailWriteStatus(
            http.put()
                .uri("/admin/users/{id}", id)
                .headers(h -> h.setBearerAuth(token))
                .body(Map.of("email", email, "full_name", "Admin Race Winner", "role_id", roleId))
                .exchange()
        );
    }

    private int registerStatus(String email, String password) {
        return emailWriteStatus(
            http.post()
                .uri("/auth/register")
                .body(
                    Map.of(
                        "email",
                        email,
                        "full_name",
                        "Profile User",
                        "password",
                        password,
                        "confirm_password",
                        password
                    )
                )
                .exchange()
        );
    }

    private int emailWriteStatus(RestTestClient.ResponseSpec response) {
        var result = response.expectBody(JsonNode.class).returnResult();
        int status = result.getStatus().value();
        if (status == 409) {
            assertThat(result.getResponseBody().at("/error/code").asString())
                .isEqualTo("EMAIL_ALREADY_EXISTS");
        }
        return status;
    }

    private long register(String email, String password) {
        JsonNode response =
            http.post()
                .uri("/auth/register")
                .body(
                    Map.of(
                        "email",
                        email,
                        "full_name",
                        "Profile User",
                        "password",
                        password,
                        "confirm_password",
                        password
                    )
                )
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody(JsonNode.class)
                .returnResult()
                .getResponseBody();
        return response.at("/data/id").longValue();
    }

    private String login(String email, String password) {
        return http.post()
            .uri("/auth/login")
            .body(Map.of("email", email, "password", password))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(JsonNode.class)
            .returnResult()
            .getResponseBody()
            .at("/data/token")
            .asString();
    }
}
