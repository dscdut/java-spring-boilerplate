package com.gdsc.boilerplate.springboot.account.web;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Role")
public record RoleDto(Long id, String name) {}
