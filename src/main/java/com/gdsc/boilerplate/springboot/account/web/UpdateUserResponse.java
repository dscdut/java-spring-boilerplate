package com.gdsc.boilerplate.springboot.account.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record UpdateUserResponse(
    Long id,
    @JsonProperty("full_name") String fullName,
    String email,
    RoleDto role
) {}
