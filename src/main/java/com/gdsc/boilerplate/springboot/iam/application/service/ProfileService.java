package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.ProfileUseCase;
import com.gdsc.boilerplate.springboot.iam.domain.exception.DuplicateEmailException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.UserNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.WriteConflictException;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService implements ProfileUseCase {

    private final UserRepository userRepository;

    @Override
    @Transactional
    public AccountView updateProfile(Long authenticatedUserId, String fullName, String email) {
        User user =
            userRepository
                .findById(authenticatedUserId)
                .orElseThrow(UserNotFoundException::new);
        if (userRepository.existsByEmailAndIdNot(email, authenticatedUserId)) {
            throw new DuplicateEmailException();
        }
        user.updateProfile(fullName, email);

        return userRepository.findAccountById(authenticatedUserId)
            .orElseThrow(WriteConflictException::new);
    }
}
