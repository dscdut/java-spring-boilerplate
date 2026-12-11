package com.gdsc.boilerplate.springboot.iam.domain.exception;

public class WriteConflictException extends RuntimeException {

    public WriteConflictException(Throwable cause) {
        super(cause);
    }
}
