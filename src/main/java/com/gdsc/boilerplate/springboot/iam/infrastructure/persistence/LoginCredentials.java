package com.gdsc.boilerplate.springboot.iam.infrastructure.persistence;

public record LoginCredentials(Long id, String passwordHash, String roleName) {

    @Override
    public String toString() {
        return "LoginCredentials[id=" + id + "]";
    }
}
