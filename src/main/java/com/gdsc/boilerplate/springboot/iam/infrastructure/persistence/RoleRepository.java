package com.gdsc.boilerplate.springboot.iam.infrastructure.persistence;

import com.gdsc.boilerplate.springboot.iam.application.port.RoleLookup;
import com.gdsc.boilerplate.springboot.iam.domain.model.Role;
import org.springframework.data.repository.Repository;

public interface RoleRepository extends Repository<Role, Long>, RoleLookup {
}
