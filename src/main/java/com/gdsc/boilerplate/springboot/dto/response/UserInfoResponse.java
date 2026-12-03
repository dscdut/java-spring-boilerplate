package com.gdsc.boilerplate.springboot.dto.response;

public record UserInfoResponse(Long id, String full_name, String email, RoleDto role) {}
