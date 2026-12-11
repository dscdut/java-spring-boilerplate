package com.gdsc.boilerplate.springboot.iam.infrastructure.web.login;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;

public record LoginRequest(
    @NotEmpty(message = "{email_not_empty}")
    @Schema(example = "jane.doe@example.com")
    String email,
    @NotEmpty(message = "{password_not_empty}")
    @Schema(example = "Password1")
    String password
) {
    @Override
    public String toString() {
        return "LoginRequest[email=" + email + ", password=[REDACTED]]";
    }
}
