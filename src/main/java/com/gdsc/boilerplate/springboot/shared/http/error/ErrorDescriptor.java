package com.gdsc.boilerplate.springboot.shared.http.error;

public interface ErrorDescriptor {

    String code();

    String messageKey();

    String defaultMessage();
}
