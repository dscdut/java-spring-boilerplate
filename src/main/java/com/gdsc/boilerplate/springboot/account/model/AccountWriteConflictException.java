package com.gdsc.boilerplate.springboot.account.model;

public class AccountWriteConflictException extends RuntimeException {

    public AccountWriteConflictException(Throwable cause) {
        super(cause);
    }
}
