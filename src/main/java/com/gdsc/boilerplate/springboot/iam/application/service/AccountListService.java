package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.AccountListUseCase;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountListService implements AccountListUseCase {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public Page<AccountView> getPage(Pageable pageable) {
        return userRepository.findAllByOrderByIdAsc(pageable).map(AccountView::from);
    }
}
