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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class JwtTokens implements TokenIssuer {

    private final JwtProperties jwtProperties;

    @Override
    public String generateToken(Long userId) {
        final long nowMillis = System.currentTimeMillis();
        final long expirationMillis = Duration.ofMinutes(
            jwtProperties.getExpirationMinute()
        ).toMillis();

        var token = JWT.create().withSubject(Long.toString(userId));
        if (
            jwtProperties.getIssuer() != null &&
            !jwtProperties.getIssuer().isBlank()
        ) {
            token.withIssuer(jwtProperties.getIssuer());
        }
        return token
            .withIssuedAt(new Date(nowMillis))
            .withExpiresAt(new Date(nowMillis + expirationMillis))
            .sign(Algorithm.HMAC256(jwtProperties.getSecretKey()));
    }

    public Long getUserIdFromToken(String token) {
        DecodedJWT jwt = getDecodedJWT(token);
        if (
            jwt.getExpiresAt() == null ||
            jwt.getSubject() == null ||
            jwt.getSubject().isBlank()
        ) {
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

    private DecodedJWT getDecodedJWT(String token) {
        final JWTVerifier jwtVerifier = JWT.require(
            Algorithm.HMAC256(jwtProperties.getSecretKey())
        ).build();
        DecodedJWT decoded = jwtVerifier.verify(token);
        String expectedIssuer = jwtProperties.getIssuer();
        if (expectedIssuer != null && expectedIssuer.isBlank()) {
            expectedIssuer = null;
        }
        if (!Objects.equals(decoded.getIssuer(), expectedIssuer)) {
            throw new JWTVerificationException(
                "Token issuer does not match configuration"
            );
        }
        return decoded;
    }
}
