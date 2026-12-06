package com.gdsc.boilerplate.springboot.account.contract;

import java.security.Principal;

public record Identity(Long id, String email, String role) implements Principal {

    @Override
    public String getName() {
        return email;
    }
}
