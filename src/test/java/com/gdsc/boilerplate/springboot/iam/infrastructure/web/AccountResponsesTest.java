package com.gdsc.boilerplate.springboot.iam.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.gdsc.boilerplate.springboot.iam.infrastructure.web.admin.AccountCursorResponse;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.RoleDto;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UserInfoResponse;
import com.gdsc.boilerplate.springboot.shared.http.PageDto;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AccountResponsesTest {

    @Test
    void bothPaginationFormatsKeepASnapshotOfTheItems() {
        var role = new RoleDto(2L, "MEMBER");
        var member = new UserInfoResponse(1L, "Member", "member@example.test", role);
        var items = new ArrayList<>(List.of(member));
        var page = new PageDto<>(1L, items);
        var cursor = new AccountCursorResponse(items, null);

        items.clear();

        assertThat(page.items()).containsExactly(member).isUnmodifiable();
        assertThat(cursor.items()).containsExactly(member).isUnmodifiable();
    }

    @Test
    void onlyValidationErrorsIncludeAnImmutableListOfFields() {
        var field = new ApiErrorResponse.Field("email", "INVALID_FORMAT");
        var fields = new ArrayList<>(List.of(field));
        var validation = ApiErrorResponse.validation("Invalid request", fields);

        fields.clear();

        assertThat(validation.error().fields()).containsExactly(field).isUnmodifiable();
        assertThat(ApiErrorResponse.of("FORBIDDEN", "Forbidden").error().fields()).isNull();
    }
}
