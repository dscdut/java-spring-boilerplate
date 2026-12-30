package com.gdsc.boilerplate.springboot.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import com.gdsc.boilerplate.springboot.iam.application.usecase.RegistrationUseCase;
import com.gdsc.boilerplate.springboot.iam.infrastructure.token.JwtTokens;
import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.EntityManagerFactory;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///accounts_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "jwt.secretKey=test-only-signing-key-for-integration-tests",
        "DB_POOL_SIZE=4",
        "DB_CONNECTION_TIMEOUT_MS=6000",
        "DB_STATEMENT_TIMEOUT=12s",
        "DB_LOCK_TIMEOUT=2s"
    })
@AutoConfigureRestTestClient
class AccountPersistenceIT {

    @MockitoSpyBean
    PasswordEncoder encoder;

    @Autowired
    RegistrationUseCase registration;

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcTemplate database;

    @Autowired
    JwtTokens tokens;

    @Autowired
    MeterRegistry metrics;

    private Statistics stats;

    @BeforeEach
    void setup(
        @Autowired
        EntityManagerFactory factory
    ) {
        stats = factory.unwrap(SessionFactory.class).getStatistics();
    }

    @Test
    void poolAndPostgresUseTheConfiguredLimits(
        @Autowired
        HikariDataSource pool
    ) {
        assertThat(pool.getMaximumPoolSize()).isEqualTo(4);
        assertThat(pool.getConnectionTimeout()).isEqualTo(6000);
        assertThat(database.queryForObject("show transaction_isolation", String.class))
            .isEqualTo("read committed");
        assertThat(database.queryForObject("show statement_timeout", String.class))
            .isEqualTo("12s");
        assertThat(database.queryForObject("show lock_timeout", String.class)).isEqualTo("2s");
    }

    @Test
    void registrationAndLoginUseOneConnectionEach() {
        String email = "member@example.test";
        String password = "Example123";
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return call.callRealMethod();
        }).when(encoder).encode(password);

        budget(
            2,
            1,
            () -> http.post().uri("/auth/register").body(
                Map.of(
                    "email",
                    email,
                    "full_name",
                    "Member",
                    "password",
                    password,
                    "confirm_password",
                    password
                )
            ).exchange().expectStatus().isCreated()
        );
        verify(encoder).encode(password);
        budget(
            1,
            1,
            () -> http.post().uri("/auth/login")
                .body(Map.of("email", email, "password", password)).exchange().expectStatus().isOk()
        );
        assertThat(stats.getTransactionCount()).isZero();
        assertThat(stats.getEntityLoadCount()).isZero();
    }

    @Test
    void listCostIsIndependentOfPageSize() {
        var admin = createAdmin("reader@example.test");
        database.update("""
            insert into users (fullname, email, password, role_id)
            select 'Reader', i || '@example.test', password,
                   (select id from role where name='MEMBER')
            from users cross join generate_series(1, 100) i where email='reader@example.test'
            """);
        for (int size : new int[]{1, 10, 100}) {
            checkPage(admin, "/users?page_size=" + size, 3);
            checkPage(admin, "/users/cursor?page_size=" + size, 2);
        }
        checkPage(admin, "/users?page=2&page_size=100", 2);
        checkPage(admin, "/users?page=3&page_size=100", 3);
        checkPage(admin, "/users/cursor?after_id=1", 2);
        budget(
            3,
            2,
            () -> http.head().uri("/users")
                .headers(h -> h.setBearerAuth(admin)).exchange().expectStatus().isOk()
        );
    }

    private void checkPage(String admin, String path, int sql) {
        budget(
            sql,
            2,
            () -> http.get().uri(path).headers(h -> h.setBearerAuth(admin))
                .exchange().expectStatus().isOk()
        );
        assertThat(stats.getEntityLoadCount()).isZero();
    }

    @Test
    void profileAndAdminWritesStayWithinTheirQueryBudgets() {
        String adminEmail = "editor@example.test";
        String email = "target@example.test";
        var admin = createAdmin(adminEmail);
        var account = registration.register("Member", email, "Example123");
        var member = tokens.generateToken(account.id());
        String target = "/admin/users/" + account.id();
        long adminRole = database.queryForObject(
            "select id from role where name='ADMIN'",
            Long.class
        );

        budget(0, 0, () -> http.get().uri("/users").exchange().expectStatus().isUnauthorized());
        budget(
            1,
            1,
            () -> http.get().uri("/users").headers(h -> h.setBearerAuth(member))
                .exchange().expectStatus().isForbidden()
        );
        budget(3, 2, () -> update("/users", member, "Member", email, null, 200));
        budget(4, 2, () -> update("/users", member, "Renamed", email, null, 200));
        String changed = "other@example.test";
        budget(4, 2, () -> update("/users", member, "Renamed", changed, null, 200));
        budget(3, 2, () -> update("/users", member, "Rejected", adminEmail, null, 409));
        assertThat(
            database.queryForMap(
                "select fullname, email from users where id = ?",
                account.id()
            )
        ).containsEntry("fullname", "Renamed").containsEntry("email", changed);

        budget(3, 2, () -> update(target, admin, "Renamed", adminEmail, -1L, 409));
        budget(3, 2, () -> update(target, admin, "Renamed", changed, -1L, 404));
        budget(3, 2, () -> update(target, admin, "Renamed", changed, account.roleId(), 200));
        budget(4, 2, () -> update(target, admin, "Edited", changed, account.roleId(), 200));
        budget(5, 2, () -> update(target, admin, "Edited", changed, adminRole, 200));
        budget(
            3,
            2,
            () -> http.delete().uri(target).headers(h -> h.setBearerAuth(admin))
                .exchange().expectStatus().isForbidden()
        );
        budget(7, 2, () -> update(target, admin, "Edited", changed, account.roleId(), 200));
        budget(
            4,
            2,
            () -> http.delete().uri(target).headers(h -> h.setBearerAuth(admin))
                .exchange().expectStatus().isNoContent()
        );
        budget(
            1,
            1,
            () -> http.get().uri("/users").headers(h -> h.setBearerAuth(member))
                .exchange().expectStatus().isUnauthorized()
        );
    }

    private String createAdmin(String email) {
        var id = registration.register("Admin", email, "Example123").id();
        database.update(
            "update users set role_id=(select id from role where name='ADMIN')"
                + " where id=?",
            id
        );
        return tokens.generateToken(id);
    }

    private void update(
        String path,
        String token,
        String name,
        String email,
        Long role,
        int status
    ) {
        var body = role == null
            ? Map.of("full_name", name, "email", email)
            : Map.of("full_name", name, "email", email, "role_id", role);
        var response = http.put().uri(path).headers(h -> h.setBearerAuth(token))
            .body(body).exchange().expectStatus().isEqualTo(status);
        if (status == 409) {
            response.expectBody().jsonPath("$.error.code").isEqualTo("EMAIL_ALREADY_EXISTS");
        }
    }

    private void budget(int statements, int connections, Runnable request) {
        var acquisitions = metrics.get("hikaricp.connections.acquire").timer();
        long before = acquisitions.count();
        stats.clear();
        request.run();
        assertThat(stats.getPrepareStatementCount()).as("SQL statements").isEqualTo(statements);
        assertThat(acquisitions.count() - before).as("pool checkouts").isEqualTo(connections);
    }
}
