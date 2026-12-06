package com.gdsc.boilerplate.springboot.account.contract;

public record Credentials(Long id, String email, String passwordHash, String role) {

    @Override
    public String toString() {
        return "Credentials[id=" + id + ", email=" + email + ", passwordHash=[REDACTED], role=" + role + "]";
    }
}
