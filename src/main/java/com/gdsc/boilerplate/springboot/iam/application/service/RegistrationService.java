package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.RegistrationUseCase;
import com.gdsc.boilerplate.springboot.iam.domain.model.AccountPolicy;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.RoleRepository;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationService implements RegistrationUseCase {

    private final UserWriter userWriter;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public AccountView register(
        String fullName,
        String email,
        String password
    ) {
        userWriter.checkEmail(email);
        var memberRole = roleRepository.findByName(AccountPolicy.MEMBER);
        if (memberRole == null) {
            throw new IllegalStateException(
                "Missing seeded role " + AccountPolicy.MEMBER
            );
        }

        var user = User.register(
            fullName,
            email,
            passwordEncoder.encode(password),
            memberRole
        );
        var savedUser = userWriter.save(user);
        log.info("{} registered successfully!", savedUser.getEmail());
        return AccountView.from(savedUser);
    }
}
