package com.gdsc.boilerplate.springboot.access.bearer;

import com.gdsc.boilerplate.springboot.platform.http.error.ApiErrorWriter;
import com.gdsc.boilerplate.springboot.platform.http.error.PlatformErrorCode;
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
        errors.write(response, HttpStatus.FORBIDDEN, PlatformErrorCode.FORBIDDEN);
    }
}
