package com.gdsc.boilerplate.springboot.access.login;

import com.gdsc.boilerplate.springboot.access.error.InvalidAuthenticationException;
import com.gdsc.boilerplate.springboot.access.token.JwtTokenManager;
import com.gdsc.boilerplate.springboot.platform.security.PasswordPolicy;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoginService {

    private final JwtTokenManager jwtTokenManager;
    private final AuthenticationManager authenticationManager;

    public String login(String email, String password) {
        if (
            password.getBytes(StandardCharsets.UTF_8).length >
            PasswordPolicy.BCRYPT_MAX_BYTES
        ) {
            throw new InvalidAuthenticationException();
        }

        Authentication authentication = authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(email, password)
        );
        final Long userId = Long.valueOf(authentication.getName());
        final String token = jwtTokenManager.generateToken(userId);

        log.info("Account {} has successfully logged in!", userId);

        return token;
    }
}
