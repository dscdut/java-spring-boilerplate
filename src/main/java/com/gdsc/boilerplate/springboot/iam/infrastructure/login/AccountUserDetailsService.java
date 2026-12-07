package com.gdsc.boilerplate.springboot.iam.infrastructure.login;

import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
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

    private final UserRepository users;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(
        String email
    ) throws UsernameNotFoundException {
        var account = users.findByEmail(email)
            .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        // Login uses email; the authenticated name becomes the immutable JWT subject.
        UserDetails principal = User.withUsername(account.getId().toString())
            .password(account.getPassword())
            .authorities(account.getRole().getName())
            .build();
        log.debug(
            "{} is {}",
            account.getEmail(),
            principal.getAuthorities()
        );
        return principal;
    }
}
