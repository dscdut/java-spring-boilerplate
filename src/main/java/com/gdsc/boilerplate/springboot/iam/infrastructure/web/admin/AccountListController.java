package com.gdsc.boilerplate.springboot.iam.infrastructure.web.admin;

import com.gdsc.boilerplate.springboot.iam.application.usecase.AccountListUseCase;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UserInfoResponse;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UserMapper;
import com.gdsc.boilerplate.springboot.shared.config.AppProperties;
import com.gdsc.boilerplate.springboot.shared.http.ApiResponse;
import com.gdsc.boilerplate.springboot.shared.http.PageDto;
import com.gdsc.boilerplate.springboot.shared.http.Pagination;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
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
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "Users returned"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "Invalid pagination",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "401",
            description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "403",
            description = "Forbidden",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
        )
    })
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
        var items = result.getContent().stream()
            .map(UserMapper.INSTANCE::convertToUserInfoResponse)
            .toList();

        return ResponseEntity.ok(
            new ApiResponse<>(new PageDto<>(result.getTotalElements(), items))
        );
    }
}
