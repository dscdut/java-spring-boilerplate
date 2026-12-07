package com.gdsc.boilerplate.springboot.iam.infrastructure.login;

import com.gdsc.boilerplate.springboot.iam.application.port.Authenticator;
import com.gdsc.boilerplate.springboot.iam.domain.exception.InvalidAuthException;
import com.gdsc.boilerplate.springboot.shared.security.PasswordPolicy;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SpringAuthenticator implements Authenticator {

    private final AuthenticationManager authenticationManager;

    @Override
    public Long authenticate(String email, String password) {
        if (
            password.getBytes(StandardCharsets.UTF_8).length >
            PasswordPolicy.BCRYPT_MAX_BYTES
        ) {
            throw new InvalidAuthException();
        }
        Authentication authentication = authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(email, password)
        );
        return Long.valueOf(authentication.getName());
    }
}
