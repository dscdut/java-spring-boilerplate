package com.gdsc.boilerplate.springboot.account.application;

import com.gdsc.boilerplate.springboot.account.model.RoleIdNotExistsException;
import com.gdsc.boilerplate.springboot.account.model.User;
import com.gdsc.boilerplate.springboot.account.model.UserIdNotExistsException;
import com.gdsc.boilerplate.springboot.account.persistence.AccountWriter;
import com.gdsc.boilerplate.springboot.account.persistence.RoleRepository;
import com.gdsc.boilerplate.springboot.account.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountAdminService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final AccountWriter accountWriter;

    @Transactional
    public void delete(Long id) {
        User user = userRepository
            .findForDeletion(id)
            .orElseThrow(UserIdNotExistsException::new);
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
            .orElseThrow(UserIdNotExistsException::new);
        accountWriter.checkEmail(email, user.getId());
        var role = roleRepository
            .findById(roleId)
            .orElseThrow(RoleIdNotExistsException::new);
        user.updateProfile(fullName, email);
        user.assignRole(role);
        return AccountView.from(accountWriter.saveAndRefresh(user));
    }
}
