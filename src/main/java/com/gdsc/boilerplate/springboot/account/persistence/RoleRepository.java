package com.gdsc.boilerplate.springboot.account.persistence;

import com.gdsc.boilerplate.springboot.account.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, Long> {
    Role findByName(String userRole);
}
