package com.gdsc.boilerplate.springboot.iam.application.usecase;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;

public interface AccountListUseCase {
    Page<AccountView> getPage(Pageable pageable);

    Slice<AccountView> getAfter(long afterId, Pageable pageable);
}
