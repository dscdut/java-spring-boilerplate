package com.gdsc.boilerplate.springboot.security.jwt;

import com.gdsc.boilerplate.springboot.security.dto.LoginRequest;
import com.gdsc.boilerplate.springboot.security.dto.LoginResponse;
import com.gdsc.boilerplate.springboot.security.dto.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class JwtTokenService {

    private final JwtTokenManager jwtTokenManager;

    private final AuthenticationManager authenticationManager;

    public LoginResponse getLoginResponse(LoginRequest loginRequest) {
        final UsernamePasswordAuthenticationToken authToken =
            new UsernamePasswordAuthenticationToken(
                loginRequest.email(),
                loginRequest.password()
            );

        Authentication authentication = authenticationManager.authenticate(
            authToken
        );

        UserPrincipal userPrincipal =
            (UserPrincipal) authentication.getPrincipal();
        final String token = jwtTokenManager.generateToken(userPrincipal);

        log.info("{} has successfully logged in!", userPrincipal.getUsername());

        return new LoginResponse(token);
    }
}
