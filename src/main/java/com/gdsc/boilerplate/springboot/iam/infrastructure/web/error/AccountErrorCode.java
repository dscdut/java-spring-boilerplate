package com.gdsc.boilerplate.springboot.iam.infrastructure.web.error;

import com.gdsc.boilerplate.springboot.shared.http.error.ErrorDescriptor;

public enum AccountErrorCode implements ErrorDescriptor {
    ACCOUNT_WRITE_CONFLICT(
        "ACCOUNT_WRITE_CONFLICT",
        "error.account_write_conflict",
        "The account changed during this request"
    ),
    EMAIL_ALREADY_EXISTS(
        "EMAIL_ALREADY_EXISTS",
        "error.email_already_exists",
        "Email already exists"
    );

    private final String code;
    private final String messageKey;
    private final String defaultMessage;

    AccountErrorCode(String code, String messageKey, String defaultMessage) {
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
