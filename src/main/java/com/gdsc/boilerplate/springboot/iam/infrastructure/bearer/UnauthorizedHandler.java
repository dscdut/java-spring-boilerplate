package com.gdsc.boilerplate.springboot.iam.infrastructure.bearer;

import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorWriter;
import com.gdsc.boilerplate.springboot.shared.http.error.PlatformErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

@Component
public class UnauthorizedHandler implements AuthenticationEntryPoint {

    private final ApiErrorWriter errors;

    public UnauthorizedHandler(ApiErrorWriter errors) {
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
