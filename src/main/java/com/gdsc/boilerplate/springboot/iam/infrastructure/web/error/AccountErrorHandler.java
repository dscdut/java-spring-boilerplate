package com.gdsc.boilerplate.springboot.iam.infrastructure.web.error;

import com.gdsc.boilerplate.springboot.iam.domain.exception.WriteConflictException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.AdminDeletionDeniedException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.DuplicateEmailException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.RoleNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.UserNotFoundException;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.shared.http.error.ErrorResponseBuilder;
import com.gdsc.boilerplate.springboot.shared.http.error.PlatformErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class AccountErrorHandler {

    private final ErrorResponseBuilder errors;

    @ExceptionHandler({
        UserNotFoundException.class,
        RoleNotFoundException.class,
    })
    ResponseEntity<ApiErrorResponse> notFound() {
        return errors.error(HttpStatus.NOT_FOUND, PlatformErrorCode.NOT_FOUND);
    }

    @ExceptionHandler(WriteConflictException.class)
    ResponseEntity<ApiErrorResponse> concurrentWrite() {
        return errors.error(
            HttpStatus.CONFLICT,
            AccountErrorCode.ACCOUNT_WRITE_CONFLICT
        );
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ResponseEntity<ApiErrorResponse> emailConflict() {
        return errors.error(
            HttpStatus.CONFLICT,
            AccountErrorCode.EMAIL_ALREADY_EXISTS
        );
    }

    @ExceptionHandler(AdminDeletionDeniedException.class)
    ResponseEntity<ApiErrorResponse> forbidden() {
        return errors.error(HttpStatus.FORBIDDEN, PlatformErrorCode.FORBIDDEN);
    }
}
