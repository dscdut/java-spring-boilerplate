package com.gdsc.boilerplate.springboot.access.web;

public record LoginResponse(String token) {
    @Override
    public String toString() {
        return "LoginResponse[token=[REDACTED]]";
    }
}
