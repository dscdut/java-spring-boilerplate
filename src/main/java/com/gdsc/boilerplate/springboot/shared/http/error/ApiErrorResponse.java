package com.gdsc.boilerplate.springboot.shared.http.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

public record ApiErrorResponse(Error error) {
    public record Error(
        String code,
        String message,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        List<Field> fields
    ) {
    }

    public record Field(String field, String code) {
    }

    public static ApiErrorResponse of(String code, String message) {
        return new ApiErrorResponse(new Error(code, message, null));
    }

    public static ApiErrorResponse validation(
        String message,
        List<Field> fields
    ) {
        return new ApiErrorResponse(
            new Error("VALIDATION_FAILED", message, fields)
        );
    }
}
