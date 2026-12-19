package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.RegistrationUseCase;
import com.gdsc.boilerplate.springboot.iam.domain.model.AccountPolicy;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.RoleRepository;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationService implements RegistrationUseCase {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactions;

    @Override
    public AccountView register(
        String fullName,
        String email,
        String password
    ) {
        var passwordHash = passwordEncoder.encode(password);
        var account = transactions.execute(status -> createAccount(fullName, email, passwordHash));
        log.info("Registered account {}", account.id());
        return account;
    }

    private AccountView createAccount(String fullName, String email, String passwordHash) {
        var memberRole = roleRepository.findByName(AccountPolicy.MEMBER);
        if (memberRole == null) {
            throw new IllegalStateException(
                "Missing seeded role " + AccountPolicy.MEMBER
            );
        }

        var user = User.register(fullName, email, passwordHash, memberRole);
        return AccountView.from(userRepository.save(user));
    }
}
