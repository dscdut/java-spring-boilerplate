package com.gdsc.boilerplate.springboot.account.web.admin;

import com.gdsc.boilerplate.springboot.account.application.AccountListService;
import com.gdsc.boilerplate.springboot.account.web.UserInfoResponse;
import com.gdsc.boilerplate.springboot.account.web.UserMapper;
import com.gdsc.boilerplate.springboot.platform.config.AppProperties;
import com.gdsc.boilerplate.springboot.platform.http.ApiResponse;
import com.gdsc.boilerplate.springboot.platform.http.PageDto;
import com.gdsc.boilerplate.springboot.platform.http.PaginationSupport;
import com.gdsc.boilerplate.springboot.platform.http.error.ApiErrorResponse;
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
public class UserController {

    private final AccountListService accountListService;
    private final AppProperties appProperties;

    @GetMapping
    @Operation(operationId = "filterUser", tags = "user")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Users returned"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid pagination", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<PageDto<UserInfoResponse>>> listUsers(
        @Positive(message = "{greater_zero}")
        @RequestParam(name = "page_size", defaultValue = "${app.pagination.default-page-size}") int pageSize,
        @Positive(message = "{greater_zero}")
        @RequestParam(name = "page", defaultValue = "${app.pagination.default-page}") int page
    ) {
        var pageable = PaginationSupport.toPageable(
            page,
            pageSize,
            appProperties.getPagination().getMaxPageSize()
        );
        var result = accountListService.getPage(pageable);
        var items = result.getContent().stream().map(UserMapper.INSTANCE::convertToUserInfoResponse).toList();
        return ResponseEntity.ok(new ApiResponse<>(new PageDto<>(result.getTotalElements(), items)));
    }
}
