package com.gdsc.boilerplate.springboot.platform.http.error;

public interface ErrorDescriptor {

    String code();

    String messageKey();

    String defaultMessage();
}
