package com.gdsc.boilerplate.springboot.mapper.user;

import com.gdsc.boilerplate.springboot.dto.response.RoleDto;
import com.gdsc.boilerplate.springboot.dto.response.UpdateUserResponse;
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

    RoleDto convertToRoleDto(Role role);

    @Mapping(source = "user.fullname", target = "fullName")
    UserInfoResponse convertToUserInfoResponse(User user);

    @Mapping(source = "user.fullname", target = "fullName")
    @Mapping(source = "role", target = "role")
    UpdateUserResponse convertToUpdateUserResponse(User user, Role role);
}
