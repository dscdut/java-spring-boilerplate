package com.gdsc.boilerplate.springboot.iam.infrastructure.web.admin;

import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UserInfoResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AccountCursorResponse(
    List<UserInfoResponse> items,
    @Schema(nullable = true, description = "Use this ID as after_id. Null marks the last page.")
    @Nullable
    Long nextAfterId
) {
    public AccountCursorResponse {
        items = List.copyOf(items);
    }
}
