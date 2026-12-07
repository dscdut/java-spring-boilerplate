package com.gdsc.boilerplate.springboot.iam.application.port;

import com.gdsc.boilerplate.springboot.iam.domain.model.Role;
import java.util.Optional;

public interface RoleLookup {
    Optional<Role> findById(Long id);

    Role findByName(String name);
}
