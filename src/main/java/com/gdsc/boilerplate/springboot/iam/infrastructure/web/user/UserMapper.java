package com.gdsc.boilerplate.springboot.iam.infrastructure.web.user;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

@Mapper(unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface UserMapper {
    UserMapper INSTANCE = Mappers.getMapper(UserMapper.class);

    default RoleDto convertToRoleDto(AccountView accountView) {
        return new RoleDto(accountView.roleId(), accountView.roleName());
    }

    @Mapping(target = "role", expression = "java(convertToRoleDto(accountView))")
    UpdateUserResponse toUpdateUserResponse(AccountView accountView);

    @Mapping(target = "role", expression = "java(convertToRoleDto(accountView))")
    UserInfoResponse convertToUserInfoResponse(AccountView accountView);

    List<UserInfoResponse> toUserInfoResponses(List<AccountView> accounts);
}
