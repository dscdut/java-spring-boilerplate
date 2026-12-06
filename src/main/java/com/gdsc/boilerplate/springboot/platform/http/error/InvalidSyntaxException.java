package com.gdsc.boilerplate.springboot.platform.http.error;

import java.util.List;

public class InvalidSyntaxException extends RuntimeException {

    private final List<ApiErrorResponse.Field> fields;

    public InvalidSyntaxException(List<ApiErrorResponse.Field> fields) {
        this.fields = List.copyOf(fields);
    }

    public InvalidSyntaxException(String field, String code) {
        this(List.of(new ApiErrorResponse.Field(field, code)));
    }

    public List<ApiErrorResponse.Field> getFields() {
        return fields;
    }
}
