package com.gdsc.boilerplate.springboot.exceptions;

import java.util.List;

public class InvalidSyntaxException extends RuntimeException {

    private final List<ApiErrorResponse.Field> fields = List.of(
        new ApiErrorResponse.Field("confirm_password", "MISMATCH")
    );

    public List<ApiErrorResponse.Field> getFields() {
        return fields;
    }
}
