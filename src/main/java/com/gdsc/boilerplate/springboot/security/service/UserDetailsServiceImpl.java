package com.gdsc.boilerplate.springboot.security.service;

import com.gdsc.boilerplate.springboot.exceptions.InvalidAuthenticationException;
import com.gdsc.boilerplate.springboot.model.User;
import com.gdsc.boilerplate.springboot.repository.UserRepository;
import com.gdsc.boilerplate.springboot.security.dto.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(
        String username
    ) throws UsernameNotFoundException {
        final User authenticatedUser = userRepository.findByEmail(username);
        if (authenticatedUser == null) {
            throw new InvalidAuthenticationException();
        }
        UserPrincipal principal = UserPrincipal.build(authenticatedUser);
        log.debug(
            "{} is {}",
            authenticatedUser.getEmail(),
            principal.getAuthorities()
        );
        return principal;
    }

    @Transactional(readOnly = true)
    public UserPrincipal loadUserByUserId(
        Long userId
    ) throws UsernameNotFoundException {
        final User authenticatedUser = userRepository
            .findById(userId)
            .orElseThrow(InvalidAuthenticationException::new);

        UserPrincipal principal = UserPrincipal.build(authenticatedUser);
        log.debug(
            "{} is {}",
            authenticatedUser.getEmail(),
            principal.getAuthorities()
        );
        return principal;
    }
}
