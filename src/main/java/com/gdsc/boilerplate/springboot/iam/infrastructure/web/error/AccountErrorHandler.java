package com.gdsc.boilerplate.springboot.iam.infrastructure.web.error;

import com.gdsc.boilerplate.springboot.iam.domain.exception.AdminDeletionDeniedException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.DuplicateEmailException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.LastAdminRequiredException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.RoleNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.UserNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.WriteConflictException;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.shared.http.error.ErrorResponseBuilder;
import com.gdsc.boilerplate.springboot.shared.http.error.PlatformErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice(basePackages = "com.gdsc.boilerplate.springboot.iam.infrastructure.web")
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

    @ExceptionHandler({WriteConflictException.class, OptimisticLockingFailureException.class})
    ResponseEntity<ApiErrorResponse> concurrentWrite() {
        return errors.error(HttpStatus.CONFLICT, AccountErrorCode.ACCOUNT_WRITE_CONFLICT);
    }

    @ExceptionHandler(CannotAcquireLockException.class)
    ResponseEntity<ApiErrorResponse> lockUnavailable() {
        return errors
            .error(HttpStatus.SERVICE_UNAVAILABLE, AccountErrorCode.ACCOUNT_LOCK_UNAVAILABLE);
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ResponseEntity<ApiErrorResponse> emailConflict() {
        return errors.error(HttpStatus.CONFLICT, AccountErrorCode.EMAIL_ALREADY_EXISTS);
    }

    @ExceptionHandler(LastAdminRequiredException.class)
    ResponseEntity<ApiErrorResponse> lastAdminRequired() {
        return errors.error(HttpStatus.CONFLICT, AccountErrorCode.LAST_ADMIN_REQUIRED);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiErrorResponse> constraintViolation(ConstraintViolationException error) {
        if (User.EMAIL_UNIQUE_CONSTRAINT.equalsIgnoreCase(error.getConstraintName())) {
            return emailConflict();
        }
        log.error("Unexpected account constraint violation", error);
        return errors.error(
            HttpStatus.INTERNAL_SERVER_ERROR,
            PlatformErrorCode.INTERNAL_SERVER_ERROR
        );
    }

    @ExceptionHandler(AdminDeletionDeniedException.class)
    ResponseEntity<ApiErrorResponse> forbidden() {
        return errors.error(HttpStatus.FORBIDDEN, PlatformErrorCode.FORBIDDEN);
    }
}
