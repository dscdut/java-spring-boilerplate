package com.gdsc.boilerplate.springboot.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import com.gdsc.boilerplate.springboot.iam.application.usecase.AccountListUseCase;
import com.gdsc.boilerplate.springboot.iam.application.usecase.RegistrationUseCase;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest(
    properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///accounts_test",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "jwt.secretKey=test-only-signing-key-for-integration-tests"
    })
class AccountPersistenceIT {

    @MockitoSpyBean
    PasswordEncoder encoder;

    @Autowired
    RegistrationUseCase registration;

    @Autowired
    AccountListUseCase accounts;

    @Autowired
    UserDetailsService logins;

    @Autowired
    EntityManagerFactory factory;

    @Test
    void registrationUsesOneConnectionAndLoginAndListingLoadNoEntities() {
        String password = "Example123";
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return call.callRealMethod();
        }).when(encoder).encode(password);
        var stats = factory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        var account = registration.register("Member", "member@example.test", password);
        verify(encoder).encode(password);

        assertThat(stats.getConnectCount()).isEqualTo(1);
        assertThat(stats.getPrepareStatementCount()).isEqualTo(2);

        stats.clear();
        var login = logins.loadUserByUsername(account.email());
        assertThat(login.getUsername()).isEqualTo(account.id().toString());
        assertThat(stats.getTransactionCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isEqualTo(1);
        assertThat(stats.getEntityLoadCount()).isZero();

        stats.clear();
        var page = accounts.getPage(PageRequest.of(0, 1));
        assertThat(page.getContent()).containsExactly(account);
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(stats.getEntityLoadCount()).isZero();
    }
}
