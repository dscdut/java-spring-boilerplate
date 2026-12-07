package com.gdsc.boilerplate.springboot.iam.infrastructure.web.registration;

import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record RegistrationResponse(
    Long id,
    String email,
    @JsonProperty("full_name") String fullName
) {}
