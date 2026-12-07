package com.gdsc.boilerplate.springboot.iam.application.port;

import com.gdsc.boilerplate.springboot.iam.domain.model.User;

public interface AccountWrites {
    void checkEmail(String email);

    void checkEmail(String email, Long userId);

    User save(User user);

    User saveAndRefresh(User user);
}
