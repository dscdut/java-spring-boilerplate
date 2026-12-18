package com.gdsc.boilerplate.springboot.iam.infrastructure.login;

import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccountUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    @Override
    public UserDetails loadUserByUsername(
        String email
    ) throws UsernameNotFoundException {
        var account = users.findByEmail(email)
            .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        // Login uses email; the authenticated name becomes the immutable JWT subject.
        return User.withUsername(account.id().toString())
            .password(account.passwordHash())
            .authorities(account.roleName())
            .build();
    }
}
