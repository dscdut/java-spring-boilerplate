package com.gdsc.boilerplate.springboot.service;

import com.gdsc.boilerplate.springboot.configuration.AppProperties;
import com.gdsc.boilerplate.springboot.configuration.dto.PageDto;
import com.gdsc.boilerplate.springboot.dto.request.UpdateUserRequest;
import com.gdsc.boilerplate.springboot.dto.request.UserUpdateInformationRequest;
import com.gdsc.boilerplate.springboot.dto.response.UpdateUserResponse;
import com.gdsc.boilerplate.springboot.dto.response.UserInfoResponse;
import com.gdsc.boilerplate.springboot.exceptions.EmailAlreadyExistsException;
import com.gdsc.boilerplate.springboot.exceptions.InternalServerException;
import com.gdsc.boilerplate.springboot.exceptions.UnauthorizedAdminDeleteOtherAdminsException;
import com.gdsc.boilerplate.springboot.exceptions.UserIdNotExistsException;
import com.gdsc.boilerplate.springboot.mapper.user.UserMapper;
import com.gdsc.boilerplate.springboot.model.Role;
import com.gdsc.boilerplate.springboot.model.User;
import com.gdsc.boilerplate.springboot.repository.UserRepository;
import com.gdsc.boilerplate.springboot.security.dto.RegistrationRequest;
import com.gdsc.boilerplate.springboot.security.dto.RegistrationResponse;
import com.gdsc.boilerplate.springboot.security.mapper.AuthenticationMapper;
import com.gdsc.boilerplate.springboot.security.service.RoleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder bCryptPasswordEncoder;
    private final UserValidationService userValidationService;
    private final RoleService roleService;
    private final AppProperties appProperties;

    @Override
    @Transactional(readOnly = true)
    public User findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    @Override
    @Transactional
    public RegistrationResponse registration(
        RegistrationRequest registrationRequest
    ) {
        userValidationService.checkEmail(registrationRequest.email());

        final User user = AuthenticationMapper.INSTANCE.convertToUser(
            registrationRequest
        );
        user.setPassword(bCryptPasswordEncoder.encode(user.getPassword()));

        final Role memberRole = roleService.findByName(
            appProperties.getRoles().getMember()
        );
        if (memberRole == null) {
            throw new IllegalStateException(
                "Configured default member role does not exist: " +
                appProperties.getRoles().getMember()
            );
        }
        user.setRole(memberRole);

        try {
            User savedUser = userRepository.saveAndFlush(user);
            log.info("{} registered successfully!", savedUser.getEmail());
            return new RegistrationResponse(
                savedUser.getId(),
                savedUser.getEmail(),
                savedUser.getFullname()
            );
        } catch (DataIntegrityViolationException e) {
            if (isEmailConstraintViolation(e)) {
                throw new EmailAlreadyExistsException();
            }
            log.error("Database constraint violation during registration", e);
            throw new InternalServerException();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageDto<UserInfoResponse> getPage(Pageable pageable) {
        Page<User> page = userRepository.findAll(pageable);
        return new PageDto<>(
            page.getTotalElements(),
            page
                .getContent()
                .stream()
                .map(UserMapper.INSTANCE::convertToUserInfoResponse)
                .toList()
        );
    }

    @Override
    @Transactional
    public void deleteUserById(Long id) {
        User user = findById(id);

        if (
            appProperties
                .getRoles()
                .getAdmin()
                .equals(user.getRole().getName())
        ) {
            throw new UnauthorizedAdminDeleteOtherAdminsException();
        }

        userRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public User findById(Long id) {
        return userRepository
            .findById(id)
            .orElseThrow(UserIdNotExistsException::new);
    }

    @Override
    @Transactional
    public UpdateUserResponse updateUser(
        Long id,
        UpdateUserRequest updateUserRequest
    ) {
        userValidationService.checkEmail(updateUserRequest.email(), id);
        final User user = findById(id);
        final Role role = roleService.findById(updateUserRequest.roleId());
        user.setEmail(updateUserRequest.email());
        user.setFullname(updateUserRequest.fullName());
        user.setRole(role);
        return saveProfile(user, role);
    }

    @Override
    @Transactional
    public UpdateUserResponse updateInformationByUser(
        Long userId,
        UserUpdateInformationRequest request
    ) {
        final User user = findById(userId);
        userValidationService.checkEmail(request.email(), user.getId());
        user.setEmail(request.email());
        user.setFullname(request.fullName());
        return saveProfile(user, user.getRole());
    }

    private UpdateUserResponse saveProfile(User user, Role role) {
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            if (isEmailConstraintViolation(e)) {
                throw new EmailAlreadyExistsException();
            }
            log.error("Database constraint violation during profile update", e);
            throw new InternalServerException();
        }
        return new UpdateUserResponse(
            user.getId(),
            user.getFullname(),
            user.getEmail(),
            UserMapper.INSTANCE.convertToRoleDto(role)
        );
    }

    private boolean isEmailConstraintViolation(Throwable error) {
        String constraintName = appProperties
            .getDatabase()
            .getEmailUniqueConstraint();
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (
                cause instanceof ConstraintViolationException violation &&
                constraintName.equalsIgnoreCase(violation.getConstraintName())
            ) {
                return true;
            }
        }
        return false;
    }
}
