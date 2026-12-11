package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.port.Authenticator;
import com.gdsc.boilerplate.springboot.iam.application.port.TokenIssuer;
import com.gdsc.boilerplate.springboot.iam.application.usecase.LoginUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoginService implements LoginUseCase {

    private final Authenticator authenticator;
    private final TokenIssuer tokenIssuer;

    @Override
    public String login(String email, String password) {
        final Long userId = authenticator.authenticate(email, password);
        final String token = tokenIssuer.generateToken(userId);

        log.info("Account {} has successfully logged in!", userId);

        return token;
    }
}
