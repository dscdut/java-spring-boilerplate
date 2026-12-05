package com.gdsc.boilerplate.springboot.security.jwt;

import com.gdsc.boilerplate.springboot.exceptions.ApiErrorWriter;
import com.gdsc.boilerplate.springboot.exceptions.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

@Component
public class ApiAccessDeniedHandler implements AccessDeniedHandler {

    private final ApiErrorWriter errors;

    public ApiAccessDeniedHandler(ApiErrorWriter errors) {
        this.errors = errors;
    }

    @Override
    public void handle(
        HttpServletRequest request,
        HttpServletResponse response,
        AccessDeniedException exception
    ) throws IOException {
        errors.write(response, HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN);
    }
}
