package com.gdsc.boilerplate.springboot.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Role")
public record RoleDto(Long id, String name) {}
