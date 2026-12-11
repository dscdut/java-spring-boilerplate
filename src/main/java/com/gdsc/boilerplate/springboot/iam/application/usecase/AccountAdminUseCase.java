package com.gdsc.boilerplate.springboot.iam.application.usecase;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;

public interface AccountAdminUseCase {
    void delete(Long id);

    AccountView update(Long id, String fullName, String email, Long roleId);
}
