package com.gdsc.boilerplate.springboot.account.persistence;

import com.gdsc.boilerplate.springboot.account.contract.AccountLookup;
import com.gdsc.boilerplate.springboot.account.contract.Credentials;
import com.gdsc.boilerplate.springboot.account.contract.Identity;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DatabaseAccountLookup implements AccountLookup {

    private final UserRepository userRepository;

    @Override
    public Optional<Credentials> findCredentialsByEmail(String email) {
        return userRepository.findCredentialsByEmail(email);
    }

    @Override
    public Optional<Identity> findIdentityById(Long id) {
        return userRepository.findIdentityById(id);
    }
}
