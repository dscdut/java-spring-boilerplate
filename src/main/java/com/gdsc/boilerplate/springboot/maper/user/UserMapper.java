package com.gdsc.boilerplate.springboot.maper.user;

import com.gdsc.boilerplate.springboot.configuration.dto.user.UserDto;
import com.gdsc.boilerplate.springboot.dto.request.UpdateUserRequest;
import com.gdsc.boilerplate.springboot.dto.request.UserUpdateInformationRequest;
import com.gdsc.boilerplate.springboot.dto.response.RoleDto;
import com.gdsc.boilerplate.springboot.dto.response.UserInfoResponse;
import com.gdsc.boilerplate.springboot.model.Role;
import com.gdsc.boilerplate.springboot.model.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserMapper {
    UserMapper INSTANCE = Mappers.getMapper(UserMapper.class);

    UserDto convertToUserDto(User user);
    User convertToUser(UpdateUserRequest updateUserRequest);

    User convertToUser(
        UserUpdateInformationRequest userUpdateInformationRequest
    );
    RoleDto convertToRoleDto(Role role);

    @Mapping(source = "user.fullname", target = "full_name")
    UserInfoResponse convertToUserInfoResponse(User user);
}
