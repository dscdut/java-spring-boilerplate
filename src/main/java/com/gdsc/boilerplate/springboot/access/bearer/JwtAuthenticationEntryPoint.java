package com.gdsc.boilerplate.springboot.access.bearer;

import com.gdsc.boilerplate.springboot.platform.http.error.ApiErrorWriter;
import com.gdsc.boilerplate.springboot.platform.http.error.PlatformErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

@Component
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ApiErrorWriter errors;

    public JwtAuthenticationEntryPoint(ApiErrorWriter errors) {
        this.errors = errors;
    }

    @Override
    public void commence(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException exception
    ) throws IOException {
        errors.write(
            response,
            HttpStatus.UNAUTHORIZED,
            PlatformErrorCode.UNAUTHORIZED
        );
    }
}
