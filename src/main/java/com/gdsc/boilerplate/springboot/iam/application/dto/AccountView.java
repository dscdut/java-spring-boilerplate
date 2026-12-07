package com.gdsc.boilerplate.springboot.iam.application.dto;

import com.gdsc.boilerplate.springboot.iam.domain.model.User;

public record AccountView(Long id, String fullName, String email, Long roleId, String roleName) {

    public static AccountView from(User user) {
        return new AccountView(
            user.getId(),
            user.getFullname(),
            user.getEmail(),
            user.getRole().getId(),
            user.getRole().getName()
        );
    }
}
