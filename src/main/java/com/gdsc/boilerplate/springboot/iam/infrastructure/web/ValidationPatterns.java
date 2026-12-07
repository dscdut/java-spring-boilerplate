package com.gdsc.boilerplate.springboot.iam.infrastructure.web;

public final class ValidationPatterns {

    public static final String FULL_NAME_REGEXP = "^[a-zA-Z]+([ '-][a-zA-Z]+)*$";
    public static final String EMAIL_REGEXP =
        "^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$";
    public static final String PASSWORD_REGEXP =
        "^(?=.*[0-9])(?=.*[A-Z]).{7,50}$";

    private ValidationPatterns() {
        throw new UnsupportedOperationException();
    }
}
