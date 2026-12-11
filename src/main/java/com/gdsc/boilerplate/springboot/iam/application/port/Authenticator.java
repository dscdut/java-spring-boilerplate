package com.gdsc.boilerplate.springboot.iam.application.port;

public interface Authenticator {
    Long authenticate(String email, String password);
}
