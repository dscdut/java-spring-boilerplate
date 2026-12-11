package com.gdsc.boilerplate.springboot.iam.infrastructure.web.profile;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.ProfileUseCase;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UpdateUserResponse;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UserMapper;
import com.gdsc.boilerplate.springboot.shared.http.ApiResponse;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/users")
public class ProfileController {

    private final ProfileUseCase profileService;

    @PutMapping(
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(operationId = "updateUser", tags = "user")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "User updated"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "Invalid request",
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
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "409",
            description = "Email already exists or a concurrent account write conflicted",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
        )
    })
    public ResponseEntity<ApiResponse<UpdateUserResponse>> updateProfile(
        @Valid
        @RequestBody
        UpdateProfileRequest request,
        @AuthenticationPrincipal
        Long authenticatedUserId
    ) {
        AccountView updated = profileService.updateProfile(
            authenticatedUserId,
            request.fullName(),
            request.email()
        );
        return ResponseEntity.ok(
            new ApiResponse<>(UserMapper.INSTANCE.toUpdateUserResponse(updated))
        );
    }
}
