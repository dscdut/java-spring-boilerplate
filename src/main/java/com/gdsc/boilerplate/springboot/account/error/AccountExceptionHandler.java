package com.gdsc.boilerplate.springboot.account.error;

import com.gdsc.boilerplate.springboot.account.model.AccountWriteConflictException;
import com.gdsc.boilerplate.springboot.account.model.CannotDeleteAdminAccountException;
import com.gdsc.boilerplate.springboot.account.model.EmailAlreadyExistsException;
import com.gdsc.boilerplate.springboot.account.model.RoleIdNotExistsException;
import com.gdsc.boilerplate.springboot.account.model.UserIdNotExistsException;
import com.gdsc.boilerplate.springboot.platform.http.error.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.platform.http.error.ErrorResponseBuilder;
import com.gdsc.boilerplate.springboot.platform.http.error.PlatformErrorCode;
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
public class AccountExceptionHandler {

    private final ErrorResponseBuilder errors;

    @ExceptionHandler({
        UserIdNotExistsException.class,
        RoleIdNotExistsException.class,
    })
    ResponseEntity<ApiErrorResponse> notFound() {
        return errors.error(HttpStatus.NOT_FOUND, PlatformErrorCode.NOT_FOUND);
    }

    @ExceptionHandler(AccountWriteConflictException.class)
    ResponseEntity<ApiErrorResponse> concurrentWrite() {
        return errors.error(
            HttpStatus.CONFLICT,
            AccountErrorCode.ACCOUNT_WRITE_CONFLICT
        );
    }

    @ExceptionHandler(EmailAlreadyExistsException.class)
    ResponseEntity<ApiErrorResponse> emailConflict() {
        return errors.error(
            HttpStatus.CONFLICT,
            AccountErrorCode.EMAIL_ALREADY_EXISTS
        );
    }

    @ExceptionHandler(CannotDeleteAdminAccountException.class)
    ResponseEntity<ApiErrorResponse> forbidden() {
        return errors.error(HttpStatus.FORBIDDEN, PlatformErrorCode.FORBIDDEN);
    }
}
