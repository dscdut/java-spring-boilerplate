package com.gdsc.boilerplate.springboot.iam.infrastructure.web.user;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record UpdateUserResponse(
    Long id,
    String fullName,
    String email,
    RoleDto role
) {
}
