package com.gdsc.boilerplate.springboot.iam.infrastructure.web.registration;

import com.gdsc.boilerplate.springboot.iam.application.service.RegistrationService;
import com.gdsc.boilerplate.springboot.shared.http.ApiResponse;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.shared.http.error.InvalidSyntaxException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/auth")
@Tag(name = "authentication")
public class RegistrationController {

    private final RegistrationService registrationService;

    @PostMapping(
        value = "/register",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(operationId = "registrationRequest")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "201",
            description = "Registration successful"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "Invalid request",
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
    public ResponseEntity<ApiResponse<RegistrationResponse>> registrationRequest(
        @Valid @RequestBody RegistrationRequest registrationRequest
    ) {
        if (
            !registrationRequest
                .password()
                .equals(registrationRequest.confirmPassword())
        ) {
            throw new InvalidSyntaxException("confirm_password", "MISMATCH");
        }

        var account = registrationService.register(
            registrationRequest.fullName(),
            registrationRequest.email(),
            registrationRequest.password()
        );
        var response = new RegistrationResponse(
            account.id(),
            account.email(),
            account.fullName()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(
            new ApiResponse<>(response)
        );
    }
}
