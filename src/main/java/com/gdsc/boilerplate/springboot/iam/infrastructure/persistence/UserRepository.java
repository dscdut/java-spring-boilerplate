package com.gdsc.boilerplate.springboot.iam.infrastructure.persistence;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {
    String ACCOUNT_VIEW = """
        select new com.gdsc.boilerplate.springboot.iam.application.dto.AccountView(
            u.id, u.fullname, u.email, r.id, r.name
        )
        from User u join u.role r
        """;

    @Query(ACCOUNT_VIEW + "order by u.id")
    Page<AccountView> findAccounts(Pageable pageable);

    @Query(ACCOUNT_VIEW + "where u.id > ?1 order by u.id")
    Slice<AccountView> findAccountsAfter(long afterId, Pageable pageable);

    @Query(ACCOUNT_VIEW + "where u.id = ?1")
    Optional<AccountView> findAccountById(Long id);

    @Query("""
        select new com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.LoginCredentials(
            u.id, u.password, u.role.name
        )
        from User u where u.email = ?1
        """)
    Optional<LoginCredentials> findByEmail(String email);

    @Query("select u.role.name from User u where u.id = ?1")
    Optional<String> findRoleNameByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = ?1")
    Optional<User> findForDeletion(Long id);

    boolean existsByEmailAndIdNot(String email, Long id);

    default boolean isEmailTaken(User user, String email) {
        return !user.getEmail().equals(email) && existsByEmailAndIdNot(email, user.getId());
    }

    boolean existsByRoleIdAndIdNot(Long roleId, Long id);
}
