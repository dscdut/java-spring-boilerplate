package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.port.AccountStore;
import com.gdsc.boilerplate.springboot.iam.application.port.AccountWrites;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import com.gdsc.boilerplate.springboot.iam.domain.exception.UserNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final AccountStore userRepository;
    private final AccountWrites accountWriter;

    @Transactional
    public AccountView updateProfile(
        Long authenticatedUserId,
        String fullName,
        String email
    ) {
        User user = userRepository
            .findById(authenticatedUserId)
            .orElseThrow(UserNotFoundException::new);
        accountWriter.checkEmail(email, user.getId());
        user.updateProfile(fullName, email);

        return AccountView.from(accountWriter.saveAndRefresh(user));
    }
}
