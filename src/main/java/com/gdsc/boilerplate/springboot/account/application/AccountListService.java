package com.gdsc.boilerplate.springboot.account.application;

import com.gdsc.boilerplate.springboot.account.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountListService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public Page<AccountView> getPage(Pageable pageable) {
        return userRepository.findAll(pageable).map(AccountView::from);
    }
}
