package com.gdsc.boilerplate.springboot.iam.infrastructure.token;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.gdsc.boilerplate.springboot.iam.application.port.TokenIssuer;
import java.time.Duration;
import java.util.Date;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class JwtTokens implements TokenIssuer {

    private final Algorithm algorithm;
    private final JWTVerifier verifier;
    private final String issuer;
    private final long expirationMillis;

    public JwtTokens(JwtProperties properties) {
        algorithm = Algorithm.HMAC256(properties.getSecretKey());
        verifier = JWT.require(algorithm).build();
        String configuredIssuer = properties.getIssuer();
        issuer = configuredIssuer == null || configuredIssuer.isBlank() ? null : configuredIssuer;
        expirationMillis = Duration.ofMinutes(properties.getExpirationMinute()).toMillis();
    }

    @Override
    public String generateToken(Long userId) {
        final long nowMillis = System.currentTimeMillis();

        var token = JWT.create().withSubject(Long.toString(userId));
        if (issuer != null) {
            token.withIssuer(issuer);
        }
        return token
            .withIssuedAt(new Date(nowMillis))
            .withExpiresAt(new Date(nowMillis + expirationMillis))
            .sign(algorithm);
    }

    public Long getUserIdFromToken(String token) {
        DecodedJWT jwt = verifier.verify(token);
        if (!Objects.equals(jwt.getIssuer(), issuer)) {
            throw new JWTVerificationException("Token issuer does not match configuration");
        }
        if (jwt.getExpiresAt() == null ||
            jwt.getSubject() == null ||
            jwt.getSubject().isBlank()) {
            throw new JWTVerificationException(
                "Token is missing required claims"
            );
        }
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new JWTVerificationException("Token subject is invalid", e);
        }
    }
}
