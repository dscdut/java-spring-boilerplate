package com.gdsc.boilerplate.springboot.iam.infrastructure.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.auth0.jwt.exceptions.JWTVerificationException;
import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class JwtTokensTest {

    @Test
    void verify_concurrentRequests_keepSubjectsAndIssuersSeparate() {
        var properties = new JwtProperties();
        properties.setSecretKey("test-only-signing-key-for-integration-tests");
        properties.setIssuer("accounts");
        var tokens = new JwtTokens(properties);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var results = new ArrayList<Future<Long>>();
            for (long id = 1; id <= 32; id++) {
                long subject = id;
                results.add(
                    executor.submit(() -> tokens.getUserIdFromToken(tokens.generateToken(subject)))
                );
            }
            for (int i = 0; i < results.size(); i++) {
                assertThat(results.get(i)).succeedsWithin(10, TimeUnit.SECONDS).isEqualTo(i + 1L);
            }
        }

        properties.setIssuer("other");
        String otherToken = new JwtTokens(properties).generateToken(1L);
        assertThatThrownBy(() -> tokens.getUserIdFromToken(otherToken))
            .isInstanceOf(JWTVerificationException.class);
    }
}
