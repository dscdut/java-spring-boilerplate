package com.gdsc.boilerplate.springboot.iam.infrastructure.web.admin;

import com.gdsc.boilerplate.springboot.iam.application.usecase.AccountListUseCase;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UserInfoResponse;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UserMapper;
import com.gdsc.boilerplate.springboot.shared.config.AppProperties;
import com.gdsc.boilerplate.springboot.shared.http.ApiResponse;
import com.gdsc.boilerplate.springboot.shared.http.PageDto;
import com.gdsc.boilerplate.springboot.shared.http.Pagination;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Validated
@RequestMapping("/users")
public class AccountListController {

    private final AccountListUseCase accountListService;
    private final AppProperties appProperties;

    @GetMapping
    @Operation(operationId = "filterUser", tags = "user")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<ApiResponse<PageDto<UserInfoResponse>>> listUsers(
        @Positive(message = "{greater_zero}")
        @RequestParam(name = "page_size", defaultValue = "${app.pagination.default-page-size}")
        int pageSize,
        @Positive(message = "{greater_zero}")
        @RequestParam(name = "page", defaultValue = "${app.pagination.default-page}")
        int page
    ) {
        var pageable = Pagination.toPageable(
            page,
            pageSize,
            appProperties.getPagination().getMaxPageSize()
        );

        var result = accountListService.getPage(pageable);
        var items = UserMapper.INSTANCE.toUserInfoResponses(result.getContent());

        return ResponseEntity.ok(
            new ApiResponse<>(new PageDto<>(result.getTotalElements(), items))
        );
    }

    @GetMapping("/cursor")
    @Operation(operationId = "listUsersAfter", tags = "user")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<ApiResponse<AccountCursorResponse>> listUsersAfter(
        @Positive(message = "{greater_zero}")
        @RequestParam(name = "after_id", required = false)
        @Nullable
        Long afterId,
        @Positive(message = "{greater_zero}")
        @RequestParam(name = "page_size", defaultValue = "${app.pagination.default-page-size}")
        int pageSize
    ) {
        var pageable = Pagination.toPageable(
            1,
            pageSize,
            appProperties.getPagination().getMaxPageSize()
        );
        var result = accountListService.getAfter(afterId == null ? 0L : afterId, pageable);
        var items = UserMapper.INSTANCE.toUserInfoResponses(result.getContent());
        Long nextAfterId = result.hasNext() ? items.getLast().id() : null;
        return ResponseEntity.ok(new ApiResponse<>(new AccountCursorResponse(items, nextAfterId)));
    }
}
