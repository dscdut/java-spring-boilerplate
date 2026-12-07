package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.port.AccountStore;
import com.gdsc.boilerplate.springboot.iam.application.port.AccountWrites;
import com.gdsc.boilerplate.springboot.iam.application.port.RoleLookup;
import com.gdsc.boilerplate.springboot.iam.domain.exception.RoleNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import com.gdsc.boilerplate.springboot.iam.domain.exception.UserNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountAdminService {

    private final AccountStore userRepository;
    private final RoleLookup roleRepository;
    private final AccountWrites accountWriter;

    @Transactional
    public void delete(Long id) {
        User user = userRepository
            .findForDeletion(id)
            .orElseThrow(UserNotFoundException::new);
        user.ensureDeletable();
        userRepository.delete(user);
    }

    @Transactional
    public AccountView update(
        Long id,
        String fullName,
        String email,
        Long roleId
    ) {
        User user = userRepository
            .findById(id)
            .orElseThrow(UserNotFoundException::new);
        accountWriter.checkEmail(email, user.getId());
        var role = roleRepository
            .findById(roleId)
            .orElseThrow(RoleNotFoundException::new);
        user.updateProfile(fullName, email);
        user.assignRole(role);
        return AccountView.from(accountWriter.saveAndRefresh(user));
    }
}
