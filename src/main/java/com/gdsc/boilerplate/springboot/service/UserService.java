package com.gdsc.boilerplate.springboot.service;

import com.gdsc.boilerplate.springboot.configuration.dto.PageDto;
import com.gdsc.boilerplate.springboot.dto.request.UpdateUserRequest;
import com.gdsc.boilerplate.springboot.dto.request.UserUpdateInformationRequest;
import com.gdsc.boilerplate.springboot.dto.response.UpdateUserResponse;
import com.gdsc.boilerplate.springboot.dto.response.UserInfoResponse;
import com.gdsc.boilerplate.springboot.model.User;
import com.gdsc.boilerplate.springboot.security.dto.AuthenticatedUserDto;
import com.gdsc.boilerplate.springboot.security.dto.RegistrationRequest;
import com.gdsc.boilerplate.springboot.security.dto.RegistrationResponse;
import org.springframework.data.domain.Pageable;

public interface UserService {
    PageDto<UserInfoResponse> getPage(Pageable pageable);

    User findByEmail(String email);

    RegistrationResponse registration(RegistrationRequest registrationRequest);

    AuthenticatedUserDto findAuthenticatedUserById(Long id);

    AuthenticatedUserDto findAuthenticatedUserByEmail(String email);

    void deleteUserById(Long id);

    UpdateUserResponse updateUser(Long id, UpdateUserRequest updateUserRequest);

    UpdateUserResponse updateInformationByUser(
        Long userId,
        UserUpdateInformationRequest userUpdateInformationRequest
    );

    User findById(Long id);
}
