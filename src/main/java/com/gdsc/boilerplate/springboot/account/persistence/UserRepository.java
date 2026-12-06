package com.gdsc.boilerplate.springboot.account.persistence;

import com.gdsc.boilerplate.springboot.account.contract.Credentials;
import com.gdsc.boilerplate.springboot.account.contract.Identity;
import com.gdsc.boilerplate.springboot.account.model.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = ?1")
    Optional<User> findForDeletion(Long id);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    @Query("select new com.gdsc.boilerplate.springboot.account.contract.Credentials(u.id, u.email, u.password, u.role.name) from User u where u.email = ?1")
    Optional<Credentials> findCredentialsByEmail(String email);

    @Query("select new com.gdsc.boilerplate.springboot.account.contract.Identity(u.id, u.email, u.role.name) from User u where u.id = ?1")
    Optional<Identity> findIdentityById(Long id);
}
