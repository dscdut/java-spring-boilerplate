package com.gdsc.boilerplate.springboot.iam.infrastructure.web.profile;

import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.usecase.ProfileUseCase;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UpdateUserResponse;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UserMapper;
import com.gdsc.boilerplate.springboot.shared.http.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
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
