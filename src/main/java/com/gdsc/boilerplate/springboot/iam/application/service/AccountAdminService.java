package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.AccountAdminUseCase;
import com.gdsc.boilerplate.springboot.iam.domain.exception.RoleNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.UserNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.RoleRepository;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountAdminService implements AccountAdminUseCase {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserWriter userWriter;

    @Override
    @Transactional
    public void delete(Long id) {
        User user = userRepository.findForDeletion(id).orElseThrow(UserNotFoundException::new);
        user.ensureDeletable();
        userRepository.delete(user);
    }

    @Override
    @Transactional
    public AccountView update(Long id, String fullName, String email, Long roleId) {
        User user = userRepository.findById(id).orElseThrow(UserNotFoundException::new);
        userWriter.checkEmail(email, user.getId());
        var role = roleRepository.findById(roleId).orElseThrow(RoleNotFoundException::new);
        user.updateProfile(fullName, email);
        user.assignRole(role);
        return AccountView.from(userWriter.saveAndRefresh(user));
    }
}
