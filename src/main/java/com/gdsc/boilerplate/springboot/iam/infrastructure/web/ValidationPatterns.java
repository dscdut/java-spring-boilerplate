package com.gdsc.boilerplate.springboot.iam.infrastructure.web;

public final class ValidationPatterns {

    // The first character and the character after each separator must be letters.
    public static final String FULL_NAME_REGEXP = "^\\p{L}(?!.*[ '-](?!\\p{L}))[\\p{L}\\p{M} '-]*$";
    // Keep the existing local-part characters and enforce DNS label boundaries.
    public static final String EMAIL_REGEXP =
        "^(?![.])(?!.*[.][.@])[a-zA-Z0-9._%+-]+@(?=.{1,253}$)"
            + "(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?[.])+[a-zA-Z]{2,63}$";
    public static final String PASSWORD_REGEXP =
        "^(?=.*[0-9])(?=.*[A-Z]).{7,50}$";

    private ValidationPatterns() {
        throw new UnsupportedOperationException();
    }
}
