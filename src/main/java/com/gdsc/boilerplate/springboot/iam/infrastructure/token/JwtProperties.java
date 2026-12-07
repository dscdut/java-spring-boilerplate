package com.gdsc.boilerplate.springboot.iam.infrastructure.token;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    private String issuer;

    private String secretKey;

    private long expirationMinute = 10;

    private int minSecretBytes = 32;

    private String headerName = "Authorization";

    private String tokenPrefix = "Bearer ";

    @PostConstruct
    void validateConfiguration() {
        if (secretKey == null || secretKey.isBlank()) {
            throw new IllegalStateException(
                "JWT_SECRET must be set to a non-blank signing key before the application can start"
            );
        }
        if (secretKey.getBytes(StandardCharsets.UTF_8).length < minSecretBytes) {
            throw new IllegalStateException(
                "JWT_SECRET must be at least " +
                minSecretBytes +
                " bytes for HMAC-SHA256 signing"
            );
        }
        if (expirationMinute <= 0) {
            throw new IllegalStateException(
                "jwt.expirationMinute must be greater than 0"
            );
        }
    }
}
