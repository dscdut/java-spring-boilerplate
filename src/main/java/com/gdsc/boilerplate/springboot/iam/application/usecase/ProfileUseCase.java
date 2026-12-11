package com.gdsc.boilerplate.springboot.iam.application.usecase;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;

public interface ProfileUseCase {
    AccountView updateProfile(Long authenticatedUserId, String fullName, String email);
}
