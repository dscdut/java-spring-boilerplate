package com.gdsc.boilerplate.springboot.account.application;

import com.gdsc.boilerplate.springboot.account.model.User;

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
