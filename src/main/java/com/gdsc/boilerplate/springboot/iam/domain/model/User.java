package com.gdsc.boilerplate.springboot.iam.domain.model;

import com.gdsc.boilerplate.springboot.iam.domain.exception.AdminDeletionDeniedException;
import com.gdsc.boilerplate.springboot.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.OptimisticLockType;
import org.hibernate.annotations.OptimisticLocking;
import org.jspecify.annotations.Nullable;

@Getter
@Entity
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@DynamicUpdate
@OptimisticLocking(type = OptimisticLockType.DIRTY)
@Table(
    name = "users",
    uniqueConstraints = @UniqueConstraint(
        name = User.EMAIL_UNIQUE_CONSTRAINT,
        columnNames = "email"
    )
)
public class User extends BaseEntity {

    public static final String EMAIL_UNIQUE_CONSTRAINT = "uk_users_email";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "fullname", nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String password;

    @ManyToOne(optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    public static User register(
        String fullName,
        String email,
        String passwordHash,
        Role memberRole
    ) {
        if (passwordHash == null ||
            !passwordHash.matches("\\$2[aby]\\$(?:0[4-9]|[12][0-9]|3[01])\\$[./A-Za-z0-9]{53}")) {
            throw new IllegalArgumentException("Password must be a BCrypt hash");
        }
        if (!AccountPolicy.MEMBER.equals(memberRole.getName())) {
            throw new IllegalArgumentException("New accounts must have MEMBER role");
        }
        User user = new User();
        user.fullName = fullName;
        user.email = email;
        user.password = passwordHash;
        user.role = memberRole;
        return user;
    }

    public void updateProfile(String fullName, String email) {
        this.fullName = fullName;
        this.email = email;
    }

    public void assignRole(Role role) {
        this.role = Objects.requireNonNull(role);
    }

    public void ensureDeletable() {
        if (AccountPolicy.ADMIN.equals(role.getName())) {
            throw new AdminDeletionDeniedException();
        }
    }
}
