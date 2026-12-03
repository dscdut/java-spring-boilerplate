package com.gdsc.boilerplate.springboot.service;

import com.gdsc.boilerplate.springboot.configuration.dto.PageDto;
import com.gdsc.boilerplate.springboot.dto.request.UpdateUserRequest;
import com.gdsc.boilerplate.springboot.dto.request.UserUpdateInformationRequest;
import com.gdsc.boilerplate.springboot.dto.response.UpdateUserResponse;
import com.gdsc.boilerplate.springboot.dto.response.UserInfoResponse;
import com.gdsc.boilerplate.springboot.exceptions.EmailAlreadyExistsException;
import com.gdsc.boilerplate.springboot.exceptions.InternalServerException;
import com.gdsc.boilerplate.springboot.exceptions.InvalidAuthenticationException;
import com.gdsc.boilerplate.springboot.exceptions.UnauthorizedAdminDeleteOtherAdminsException;
import com.gdsc.boilerplate.springboot.exceptions.UserIdNotExistsException;
import com.gdsc.boilerplate.springboot.maper.user.UserMapper;
import com.gdsc.boilerplate.springboot.model.Role;
import com.gdsc.boilerplate.springboot.model.User;
import com.gdsc.boilerplate.springboot.repository.UserRepository;
import com.gdsc.boilerplate.springboot.security.dto.AuthenticatedUserDto;
import com.gdsc.boilerplate.springboot.security.dto.RegistrationRequest;
import com.gdsc.boilerplate.springboot.security.dto.RegistrationResponse;
import com.gdsc.boilerplate.springboot.security.mapper.AuthenticationMapper;
import com.gdsc.boilerplate.springboot.security.mapper.RoleMapper;
import com.gdsc.boilerplate.springboot.security.service.RoleService;
import com.gdsc.boilerplate.springboot.utils.ProjectConstants;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final String EMAIL_UNIQUE_CONSTRAINT =
        "uk6dotkott2kjsp8vw4d0m25fb7";

    private static final String REGISTRATION_SUCCESSFUL =
        "registration_successful";

    private final UserRepository userRepository;

    private final BCryptPasswordEncoder bCryptPasswordEncoder;

    private final UserValidationService userValidationService;

    private final RoleService roleService;

    @Override
    public User findByEmail(String email) {
        User user = userRepository.findByEmail(email);

        return user;
    }

    @Override
    public RegistrationResponse registration(
        RegistrationRequest registrationRequest
    ) {
        userValidationService.checkEmail(registrationRequest.email());

        final User user = AuthenticationMapper.INSTANCE.convertToUser(
            registrationRequest
        );
        user.setPassword(bCryptPasswordEncoder.encode(user.getPassword()));

        final Role role = roleService.findByName(ProjectConstants.ROLE_MEMBER);
        final Role roleMap = RoleMapper.INSTANCE.convertToRole(
            role.getId(),
            role.getName()
        );

        user.setRole(roleMap);

        try {
            final String fullname = registrationRequest.full_name();
            final String email = registrationRequest.email();

            user.setFullname(fullname);
            User savedUser = userRepository.saveAndFlush(user);
            Long userId = savedUser.getId();

            log.info("{} registered successfully!", email);

            return new RegistrationResponse(userId, email, fullname);
        } catch (DataIntegrityViolationException e) {
            if (
                isEmailConstraintViolation(e)
            ) throw new EmailAlreadyExistsException();
            throw new InternalServerException();
        } catch (Exception e) {
            throw new InternalServerException();
        }
    }

    @Override
    public AuthenticatedUserDto findAuthenticatedUserById(Long id) {
        final User user = userRepository.findById(id).orElse(null);

        if (user == null) {
            throw new InvalidAuthenticationException();
        }

        return AuthenticationMapper.INSTANCE.convertToAuthenticatedUserDto(
            user
        );
    }

    @Override
    public AuthenticatedUserDto findAuthenticatedUserByEmail(String email) {
        final User user = findByEmail(email);

        if (user == null) {
            throw new InvalidAuthenticationException();
        }

        return AuthenticationMapper.INSTANCE.convertToAuthenticatedUserDto(
            user
        );
    }

    @Override
    public PageDto<UserInfoResponse> getPage(Pageable pageable) {
        Page<User> page = userRepository.findAll(pageable);
        return new PageDto<>(
            page.getTotalElements(),
            page
                .getContent()
                .stream()
                .map(UserMapper.INSTANCE::convertToUserInfoResponse)
                .collect(Collectors.toList())
        );
    }

    @Override
    public void deleteUserById(Long id) {
        User user = this.findById(id);

        if (user.getRole().getName().equals(ProjectConstants.ROLE_ADMIN)) {
            throw new UnauthorizedAdminDeleteOtherAdminsException();
        }

        try {
            userRepository.deleteById(id);
        } catch (Exception e) {
            throw new InternalServerException();
        }
    }

    @Override
    public User findById(Long id) {
        Optional<User> optionalUser = userRepository.findById(id);

        if (optionalUser.isEmpty()) {
            throw new UserIdNotExistsException();
        }

        return optionalUser.get();
    }

    @Override
    public UpdateUserResponse updateUser(
        Long id,
        UpdateUserRequest updateUserRequest
    ) {
        userValidationService.checkEmail(updateUserRequest.email(), id);
        final User user = findById(id);
        final Role role = roleService.findById(updateUserRequest.role_id());
        user.setEmail(updateUserRequest.email());
        user.setFullname(updateUserRequest.full_name());
        user.setRole(
            RoleMapper.INSTANCE.convertToRole(
                updateUserRequest.role_id(),
                role.getName()
            )
        );
        return saveProfile(user, role);
    }

    @Override
    public UpdateUserResponse updateInformationByUser(
        Long userId,
        UserUpdateInformationRequest userUpdateInformationRequest
    ) {
        final User user = findById(userId);
        userValidationService.checkEmail(
            userUpdateInformationRequest.email(),
            user.getId()
        );
        user.setEmail(userUpdateInformationRequest.email());
        user.setFullname(userUpdateInformationRequest.full_name());
        return saveProfile(user, user.getRole());
    }

    private UpdateUserResponse saveProfile(User user, Role role) {
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            if (
                isEmailConstraintViolation(e)
            ) throw new EmailAlreadyExistsException();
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
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (
                cause instanceof ConstraintViolationException violation &&
                EMAIL_UNIQUE_CONSTRAINT.equals(violation.getConstraintName())
            ) return true;
        }
        return false;
    }
}
