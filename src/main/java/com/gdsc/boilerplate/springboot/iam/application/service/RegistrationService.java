package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.port.AccountWrites;
import com.gdsc.boilerplate.springboot.iam.application.port.RoleLookup;
import com.gdsc.boilerplate.springboot.iam.domain.model.AccountPolicy;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final AccountWrites accountWriter;
    private final RoleLookup roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public AccountView register(
        String fullName,
        String email,
        String password
    ) {
        accountWriter.checkEmail(email);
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
        var savedUser = accountWriter.save(user);
        log.info("{} registered successfully!", savedUser.getEmail());
        return AccountView.from(savedUser);
    }
}
