package com.gdsc.boilerplate.springboot.security.mapper;

import com.gdsc.boilerplate.springboot.model.User;
import com.gdsc.boilerplate.springboot.security.dto.RegistrationRequest;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AuthenticationMapper {
    AuthenticationMapper INSTANCE = Mappers.getMapper(
        AuthenticationMapper.class
    );

    @Mapping(source = "fullName", target = "fullname")
    User convertToUser(RegistrationRequest registrationRequest);
}
