package com.gdsc.boilerplate.springboot.account.application;

import com.gdsc.boilerplate.springboot.account.model.User;
import com.gdsc.boilerplate.springboot.account.model.UserIdNotExistsException;
import com.gdsc.boilerplate.springboot.account.persistence.AccountWriter;
import com.gdsc.boilerplate.springboot.account.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserRepository userRepository;
    private final AccountWriter accountWriter;

    @Transactional
    public AccountView updateProfile(
        Long authenticatedUserId,
        String fullName,
        String email
    ) {
        User user = userRepository
            .findById(authenticatedUserId)
            .orElseThrow(UserIdNotExistsException::new);
        accountWriter.checkEmail(email, user.getId());
        user.updateProfile(fullName, email);

        return AccountView.from(accountWriter.saveAndRefresh(user));
    }
}
