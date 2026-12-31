package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.AccountListUseCase;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccountListService implements AccountListUseCase {

    private final UserRepository userRepository;

    @Override
    public Page<AccountView> getPage(Pageable pageable) {
        return userRepository.findAccounts(pageable);
    }

    @Override
    public Slice<AccountView> getAfter(long afterId, Pageable pageable) {
        return userRepository.findAccountsAfter(afterId, pageable);
    }
}
