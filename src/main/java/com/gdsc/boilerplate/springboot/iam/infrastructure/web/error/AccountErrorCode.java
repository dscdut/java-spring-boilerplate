package com.gdsc.boilerplate.springboot.iam.infrastructure.web.error;

import com.gdsc.boilerplate.springboot.shared.http.error.ErrorDescriptor;

public enum AccountErrorCode implements ErrorDescriptor {
    ACCOUNT_LOCK_UNAVAILABLE(
        "ACCOUNT_LOCK_UNAVAILABLE",
        "error.account_lock_unavailable",
        "The account is temporarily busy. Try again later."
    ),
    ACCOUNT_WRITE_CONFLICT(
        "ACCOUNT_WRITE_CONFLICT",
        "error.account_write_conflict",
        "The account changed during this request"
    ),
    EMAIL_ALREADY_EXISTS(
        "EMAIL_ALREADY_EXISTS",
        "error.email_already_exists",
        "Email already exists"
    ),
    LAST_ADMIN_REQUIRED(
        "LAST_ADMIN_REQUIRED",
        "error.last_admin_required",
        "At least one account must keep the ADMIN role"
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
