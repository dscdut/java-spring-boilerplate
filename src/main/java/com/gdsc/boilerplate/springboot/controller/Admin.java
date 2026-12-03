package com.gdsc.boilerplate.springboot.controller;

import com.gdsc.boilerplate.springboot.dto.request.UpdateUserRequest;
import com.gdsc.boilerplate.springboot.dto.response.ApiResponse;
import com.gdsc.boilerplate.springboot.dto.response.UpdateUserResponse;
import com.gdsc.boilerplate.springboot.exceptions.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.service.UserService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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
public class Admin {

    private final UserService userService;

    @DeleteMapping(
        value = "/users/{id}",
        produces = MediaType.APPLICATION_JSON_VALUE
    )
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "204",
            description = "User deleted"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "Invalid user id",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "401",
            description = "Authentication required",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "403",
            description = "Forbidden",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "User not found",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
    })
    public ResponseEntity<Void> deleteUser(
        @PathVariable @Positive(message = "{user_id_invalid}") Long id
    ) {
        final Long idLong = id;
        userService.deleteUserById(idLong);

        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PutMapping(
        value = "/users/{id}",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE
    )
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "User updated"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "Invalid request",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "401",
            description = "Authentication required",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "403",
            description = "Forbidden",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "User not found",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "409",
            description = "Email already exists",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
    })
    public ResponseEntity<ApiResponse<UpdateUserResponse>> updateUser(
        @PathVariable @Positive(message = "{user_id_invalid}") Long id,
        @Valid @RequestBody UpdateUserRequest updateUserRequest
    ) {
        final Long idLong = id;
        final UpdateUserResponse updateUserResponse = userService.updateUser(
            idLong,
            updateUserRequest
        );

        return ResponseEntity.ok(new ApiResponse<>(updateUserResponse));
    }
}
