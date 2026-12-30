package com.gdsc.boilerplate.springboot.iam.application.service;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.AccountAdminUseCase;
import com.gdsc.boilerplate.springboot.iam.domain.exception.DuplicateEmailException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.LastAdminRequiredException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.RoleNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.UserNotFoundException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.WriteConflictException;
import com.gdsc.boilerplate.springboot.iam.domain.model.AccountPolicy;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.RoleRepository;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountAdminService implements AccountAdminUseCase {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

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
        if (!user.getEmail().equals(email) && userRepository.existsByEmailAndIdNot(email, id)) {
            throw new DuplicateEmailException();
        }
        var role = roleRepository.findById(roleId).orElseThrow(RoleNotFoundException::new);
        var currentRole = user.getRole();
        if (AccountPolicy.ADMIN.equals(currentRole.getName())
            && !roleId.equals(currentRole.getId())) {
            // Serialize demotions before checking for another admin in a fresh statement.
            var adminRoleId = Objects.requireNonNull(currentRole.getId());
            roleRepository.findLockedById(adminRoleId);
            if (!userRepository.existsByRoleIdAndIdNot(adminRoleId, id)) {
                throw new LastAdminRequiredException();
            }
        }
        user.updateProfile(fullName, email);
        user.assignRole(role);

        return userRepository.findAccountById(id).orElseThrow(WriteConflictException::new);
    }
}
