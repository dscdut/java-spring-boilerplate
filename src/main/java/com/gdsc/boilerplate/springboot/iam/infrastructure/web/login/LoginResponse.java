package com.gdsc.boilerplate.springboot.iam.infrastructure.web.login;

public record LoginResponse(String token) {
    @Override
    public String toString() {
        return "LoginResponse[token=[REDACTED]]";
    }
}
