package com.gdsc.boilerplate.springboot.platform.http.error;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Component
public class ErrorResponseBuilder {

    private final ExceptionMessageAccessor messageAccessor;

    public ErrorResponseBuilder() {
        this.messageAccessor = null;
    }

    @Autowired
    public ErrorResponseBuilder(ExceptionMessageAccessor messageAccessor) {
        this.messageAccessor = messageAccessor;
    }

    public ResponseEntity<ApiErrorResponse> error(
        HttpStatus status,
        ErrorDescriptor error
    ) {
        return response(
            status,
            HttpHeaders.EMPTY,
            ApiErrorResponse.of(error.code(), resolveMessage(error))
        );
    }

    public ResponseEntity<ApiErrorResponse> validation(
        List<ApiErrorResponse.Field> fields
    ) {
        return response(
            HttpStatus.BAD_REQUEST,
            HttpHeaders.EMPTY,
            ApiErrorResponse.validation(
                resolveMessage(PlatformErrorCode.VALIDATION_FAILED),
                fields
            )
        );
    }

    public ResponseEntity<ApiErrorResponse> response(
        HttpStatus status,
        HttpHeaders headers,
        ApiErrorResponse body
    ) {
        return ResponseEntity.status(status).headers(headers).body(body);
    }

    private String resolveMessage(ErrorDescriptor error) {
        return messageAccessor != null
            ? messageAccessor.getMessage(error)
            : error.defaultMessage();
    }
}
