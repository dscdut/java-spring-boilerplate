package com.gdsc.boilerplate.springboot.iam.infrastructure.web.admin;

import com.gdsc.boilerplate.springboot.iam.application.usecase.AccountAdminUseCase;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UpdateUserResponse;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.user.UserMapper;
import com.gdsc.boilerplate.springboot.shared.http.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Validated
@RequestMapping("/admin")
@SecurityRequirement(name = "bearerAuth")
public class AdminController {

    private final AccountAdminUseCase accountAdminService;

    @DeleteMapping(value = "/users/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "deleteUser", tags = "admin")
    public ResponseEntity<Void> deleteUser(
        @PathVariable
        @Positive(message = "{user_id_invalid}")
        Long id
    ) {
        accountAdminService.delete(id);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PutMapping(
        value = "/users/{id}",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(operationId = "updateUser_1", tags = "admin")
    public ResponseEntity<ApiResponse<UpdateUserResponse>> updateUser(
        @PathVariable
        @Positive(message = "{user_id_invalid}")
        Long id,
        @Valid
        @RequestBody
        UpdateUserRequest request
    ) {
        var view = accountAdminService.update(
            id,
            request.fullName(),
            request.email(),
            request.roleId()
        );

        return ResponseEntity.ok(new ApiResponse<>(UserMapper.INSTANCE.toUpdateUserResponse(view)));
    }
}
