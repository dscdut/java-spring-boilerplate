package com.gdsc.boilerplate.springboot.shared.http.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serializable;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record ApiErrorResponse(ErrorDetail error) {
    @Schema(name = "Error")
    public record ErrorDetail(
        String code,
        String message,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Nullable
        List<Field> fields
    ) {
        public ErrorDetail {
            fields = fields == null ? null : List.copyOf(fields);
        }
    }

    // InvalidSyntaxException carries these fields when serialized.
    public record Field(String field, String code) implements Serializable {}

    public static ApiErrorResponse of(String code, String message) {
        return new ApiErrorResponse(new ErrorDetail(code, message, null));
    }

    public static ApiErrorResponse validation(String message, List<Field> fields) {
        return new ApiErrorResponse(new ErrorDetail("VALIDATION_FAILED", message, fields));
    }
}
