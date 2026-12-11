package com.gdsc.boilerplate.springboot.iam.application.port;

public interface TokenIssuer {
    String generateToken(Long userId);
}
