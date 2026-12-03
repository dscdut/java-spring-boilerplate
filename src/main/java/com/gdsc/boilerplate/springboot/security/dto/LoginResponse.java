package com.gdsc.boilerplate.springboot.security.dto;

public record LoginResponse(String token) {
    @Override
    public String toString() {
        return "LoginResponse[token=[REDACTED]]";
    }
}
