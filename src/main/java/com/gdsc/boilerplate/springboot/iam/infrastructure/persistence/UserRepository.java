package com.gdsc.boilerplate.springboot.iam.infrastructure.persistence;

import com.gdsc.boilerplate.springboot.iam.application.port.AccountStore;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

public interface UserRepository extends Repository<User, Long>, AccountStore {
    <S extends User> S saveAndFlush(S entity);

    @Query("select u from User u join fetch u.role where u.email = ?1")
    Optional<User> findByEmail(String email);

    @Transactional(readOnly = true)
    @Query("select u.role.name from User u where u.id = ?1")
    Optional<String> findRoleNameByUserId(Long userId);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = ?1")
    Optional<User> findForDeletion(Long id);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);
}
