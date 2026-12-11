package com.gdsc.boilerplate.springboot.iam.infrastructure.web.error;

import com.gdsc.boilerplate.springboot.iam.domain.exception.InvalidAuthException;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.shared.http.error.ErrorResponseBuilder;
import com.gdsc.boilerplate.springboot.shared.http.error.PlatformErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
@Slf4j
public class AccessErrorHandler {

    private final ErrorResponseBuilder errors;

    @ExceptionHandler(InternalAuthenticationServiceException.class)
    ResponseEntity<ApiErrorResponse> authenticationServiceFailure(
        InternalAuthenticationServiceException ex
    ) {
        log.error("Failed to authenticate account", ex);
        return errors.error(
            HttpStatus.INTERNAL_SERVER_ERROR,
            PlatformErrorCode.INTERNAL_SERVER_ERROR
        );
    }

    @ExceptionHandler({
        InvalidAuthException.class,
        AuthenticationException.class,
    })
    ResponseEntity<ApiErrorResponse> unauthorized() {
        return errors.error(
            HttpStatus.UNAUTHORIZED,
            PlatformErrorCode.UNAUTHORIZED
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiErrorResponse> forbidden() {
        return errors.error(HttpStatus.FORBIDDEN, PlatformErrorCode.FORBIDDEN);
    }
}
