package com.gdsc.boilerplate.springboot.account.contract;

import java.util.Optional;

public interface AccountLookup {

    Optional<Credentials> findCredentialsByEmail(String email);

    Optional<Identity> findIdentityById(Long id);
}
