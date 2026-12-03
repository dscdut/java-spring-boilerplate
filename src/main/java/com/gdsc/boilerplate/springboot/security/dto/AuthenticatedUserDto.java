package com.gdsc.boilerplate.springboot.security.dto;

import com.gdsc.boilerplate.springboot.dto.response.RoleDto;

public record AuthenticatedUserDto(
    Long id,
    String fullname,
    String email,
    String password,
    RoleDto role
) {
    @Override
    public String toString() {
        return (
            "AuthenticatedUserDto[id=" +
            id +
            ", fullname=" +
            fullname +
            ", email=" +
            email +
            ", password=[REDACTED], role=" +
            role +
            "]"
        );
    }
}
