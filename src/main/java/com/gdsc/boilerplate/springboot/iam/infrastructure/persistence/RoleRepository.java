package com.gdsc.boilerplate.springboot.iam.infrastructure.persistence;

import com.gdsc.boilerplate.springboot.iam.domain.model.Role;
import jakarta.persistence.LockModeType;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface RoleRepository extends JpaRepository<Role, Long> {
    @Nullable
    Role findByName(String name);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Role findLockedById(Long id);
}
