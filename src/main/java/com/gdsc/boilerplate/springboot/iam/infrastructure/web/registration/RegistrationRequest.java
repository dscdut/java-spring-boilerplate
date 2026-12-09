package com.gdsc.boilerplate.springboot.iam.infrastructure.web.registration;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.ValidationPatterns;
import com.gdsc.boilerplate.springboot.shared.security.PasswordPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record RegistrationRequest(
    @Pattern(
        regexp = ValidationPatterns.FULL_NAME_REGEXP,
        message = "{fullname_invalid}"
    )
    @Size(max = 255)
    @NotEmpty(message = "{fullname_not_empty}")
    @Schema(example = "Jane Doe")
    @JsonProperty("full_name")
    String fullName,
    @Size(max = 255)
    @NotEmpty(message = "{email_not_empty}")
    @Pattern(
        regexp = ValidationPatterns.EMAIL_REGEXP,
        message = "{email_invalid}"
    )
    @Schema(example = "jane.doe@example.com")
    String email,
    @Pattern(
        regexp = ValidationPatterns.PASSWORD_REGEXP,
        message = "{password_invalid}"
    )
    @NotEmpty(message = "{password_not_empty}")
    @MaxUtf8Bytes(PasswordPolicy.BCRYPT_MAX_BYTES)
    @Schema(example = "Password1")
    String password,
    @NotEmpty(message = "{registration_confirm_password_not_empty}")
    @Schema(example = "Password1")
    @JsonProperty("confirm_password")
    String confirmPassword
) {
    @Override
    public String toString() {
        return (
            "RegistrationRequest[fullName=" +
            fullName +
            ", email=" +
            email +
            ", password=[REDACTED], confirmPassword=[REDACTED]]"
        );
    }
}
