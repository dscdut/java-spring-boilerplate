package com.gdsc.boilerplate.springboot.shared.http.error;

public enum PlatformErrorCode implements ErrorDescriptor {
    INVALID_REQUEST(
        "INVALID_REQUEST",
        "error.invalid_request",
        "Request is invalid"
    ),
    VALIDATION_FAILED(
        "VALIDATION_FAILED",
        "error.validation_failed",
        "Request validation failed"
    ),
    UNAUTHORIZED(
        "UNAUTHORIZED",
        "error.unauthorized",
        "Authentication is required or invalid"
    ),
    FORBIDDEN(
        "FORBIDDEN",
        "error.forbidden",
        "You do not have permission to perform this action"
    ),
    NOT_FOUND(
        "NOT_FOUND",
        "error.not_found",
        "The requested resource was not found"
    ),
    METHOD_NOT_ALLOWED(
        "METHOD_NOT_ALLOWED",
        "error.method_not_allowed",
        "Method Not Allowed"
    ),
    UNSUPPORTED_MEDIA_TYPE(
        "UNSUPPORTED_MEDIA_TYPE",
        "error.unsupported_media_type",
        "Unsupported Media Type"
    ),
    INTERNAL_SERVER_ERROR(
        "INTERNAL_SERVER_ERROR",
        "error.internal_server_error",
        "An unexpected error occurred"
    ),
    REQUEST_ERROR(
        "REQUEST_ERROR",
        "error.request_error",
        "Request error"
    );

    private final String code;
    private final String messageKey;
    private final String defaultMessage;

    PlatformErrorCode(String code, String messageKey, String defaultMessage) {
        this.code = code;
        this.messageKey = messageKey;
        this.defaultMessage = defaultMessage;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return messageKey;
    }

    @Override
    public String defaultMessage() {
        return defaultMessage;
    }
}
