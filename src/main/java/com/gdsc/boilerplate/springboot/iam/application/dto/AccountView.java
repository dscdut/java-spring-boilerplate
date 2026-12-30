package com.gdsc.boilerplate.springboot.iam.application.dto;

import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import java.util.Objects;

public record AccountView(Long id, String fullName, String email, Long roleId, String roleName) {

    public static AccountView from(User user) {
        return new AccountView(
            Objects.requireNonNull(user.getId()),
            user.getFullName(),
            user.getEmail(),
            Objects.requireNonNull(user.getRole().getId()),
            user.getRole().getName()
        );
    }
}
