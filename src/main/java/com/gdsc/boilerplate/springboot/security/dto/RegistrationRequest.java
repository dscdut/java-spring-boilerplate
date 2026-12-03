package com.gdsc.boilerplate.springboot.security.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

public record RegistrationRequest(
    @Pattern(
        regexp = "^[a-zA-Z]+([ '-][a-zA-Z]+)*$",
        message = "{fullname_invalid}"
    )
    @NotEmpty(message = "{fullname_not_empty}")
    @Schema(example = "Jane Doe")
    String full_name,
    @NotEmpty(message = "{email_not_empty}")
    @Pattern(
        regexp = "^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$",
        message = "{email_invalid}"
    )
    @Schema(example = "jane.doe@example.com")
    String email,
    @Pattern(
        regexp = "^(?=.*[0-9])(?=.*[A-Z]).{7,50}$",
        message = "{password_invalid}"
    )
    @NotEmpty(message = "{password_not_empty}")
    @Schema(example = "Password1")
    String password,
    @NotEmpty(message = "{registration_confirm_password_not_empty}")
    @Schema(example = "Password1")
    String confirm_password
) {
    @Override
    public String toString() {
        return (
            "RegistrationRequest[full_name=" +
            full_name +
            ", email=" +
            email +
            ", password=[REDACTED], confirm_password=[REDACTED]]"
        );
    }
}
