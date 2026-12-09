package com.gdsc.boilerplate.springboot.iam.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gdsc.boilerplate.springboot.iam.domain.exception.AdminDeletionDeniedException;
import org.junit.jupiter.api.Test;

class UserTest {

    private static final String HASH =
        "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

    @Test
    void registrationRequiresBcryptHashAndMemberRole() {
        var member = new Role(AccountPolicy.MEMBER);
        User user = User.register("A Name", "a@example.test", HASH, member);

        assertThat(user.getPassword()).isEqualTo(HASH);
        assertThat(user.getRole()).isSameAs(member);
        assertThatIllegalArgumentException()
            .isThrownBy(() -> User.register("A Name", "a@example.test", "plain-password", member));
        assertThatIllegalArgumentException()
            .isThrownBy(
                () -> User.register("A Name", "a@example.test", HASH, new Role(AccountPolicy.ADMIN))
            );
    }

    @Test
    void roleCanChangeAndAdminDeletionIsRejected() {
        var member = new Role(AccountPolicy.MEMBER);
        var admin = new Role(AccountPolicy.ADMIN);
        User user = User.register("A Name", "a@example.test", HASH, member);

        user.updateProfile("Changed Name", "changed@example.test");
        assertThat(user.getFullname()).isEqualTo("Changed Name");
        assertThat(user.getEmail()).isEqualTo("changed@example.test");
        user.ensureDeletable();
        user.assignRole(admin);

        assertThat(user.getRole()).isSameAs(admin);
        assertThatThrownBy(user::ensureDeletable)
            .isInstanceOf(AdminDeletionDeniedException.class);
    }
}
