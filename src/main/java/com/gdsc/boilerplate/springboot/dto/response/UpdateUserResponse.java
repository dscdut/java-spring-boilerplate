package com.gdsc.boilerplate.springboot.dto.response;

public record UpdateUserResponse(Long id, String full_name, String email, RoleDto role) {}
