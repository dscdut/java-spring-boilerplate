package com.gdsc.boilerplate.springboot.iam.infrastructure.web.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record UpdateUserRequest(
    @Pattern(regexp = ValidationPatterns.FULL_NAME_REGEXP, message = "{fullname_invalid}")
    @Size(max = 255)
    @NotEmpty(message = "{fullname_not_empty}")
    @Schema(example = "Jane Doe")
    @JsonProperty("full_name")
    String fullName,
    @Size(max = 255)
    @NotEmpty(message = "{email_not_empty}")
    @Pattern(regexp = ValidationPatterns.EMAIL_REGEXP, message = "{email_invalid}")
    @Schema(example = "jane.doe@example.com")
    String email,
    @NotNull(message = "{role_id_not_empty}")
    @JsonProperty("role_id")
    Long roleId
) {}
