package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.ProfileUseCase;
import com.gdsc.boilerplate.springboot.iam.domain.exception.UserNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService implements ProfileUseCase {

    private final UserRepository userRepository;
    private final UserWriter userWriter;

    @Override
    @Transactional
    public AccountView updateProfile(Long authenticatedUserId, String fullName, String email) {
        User user =
            userRepository
                .findById(authenticatedUserId)
                .orElseThrow(UserNotFoundException::new);
        userWriter.checkEmail(email, user.getId());
        user.updateProfile(fullName, email);

        return AccountView.from(userWriter.saveAndRefresh(user));
    }
}
