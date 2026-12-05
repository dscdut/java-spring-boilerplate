package com.gdsc.boilerplate.springboot.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.gdsc.boilerplate.springboot.utils.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record UpdateUserRequest(
    @Pattern(
        regexp = ValidationPatterns.FULL_NAME_REGEXP,
        message = "{fullname_invalid}"
    )
    @NotEmpty(message = "{fullname_not_empty}")
    @Schema(example = "Jane Doe")
    @JsonProperty("full_name")
    String fullName,
    @NotEmpty(message = "{email_not_empty}")
    @Pattern(
        regexp = ValidationPatterns.EMAIL_REGEXP,
        message = "{email_invalid}"
    )
    @Schema(example = "jane.doe@example.com")
    String email,
    @NotNull(message = "{role_id_not_empty}")
    @JsonProperty("role_id")
    Long roleId
) {}
