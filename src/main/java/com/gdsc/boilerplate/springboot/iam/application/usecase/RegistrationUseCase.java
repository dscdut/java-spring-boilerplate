package com.gdsc.boilerplate.springboot.iam.application.usecase;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;

public interface RegistrationUseCase {
    AccountView register(String fullName, String email, String password);
}
