package com.gdsc.boilerplate.springboot.access.login;

import com.gdsc.boilerplate.springboot.account.contract.AccountLookup;
import com.gdsc.boilerplate.springboot.account.contract.Credentials;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountUserDetailsService implements UserDetailsService {

    private final AccountLookup accountLookup;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(
        String username
    ) throws UsernameNotFoundException {
        Credentials credentials = accountLookup
            .findCredentialsByEmail(username)
            .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        // Login uses email; the authenticated name becomes the immutable JWT subject.
        UserDetails principal = User.withUsername(credentials.id().toString())
            .password(credentials.passwordHash())
            .authorities(credentials.role())
            .build();
        log.debug(
            "{} is {}",
            credentials.email(),
            principal.getAuthorities()
        );
        return principal;
    }
}
