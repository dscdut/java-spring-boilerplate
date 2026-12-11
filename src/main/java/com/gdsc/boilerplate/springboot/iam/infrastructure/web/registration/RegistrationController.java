package com.gdsc.boilerplate.springboot.iam.infrastructure.web.registration;

import com.gdsc.boilerplate.springboot.iam.application.usecase.RegistrationUseCase;
import com.gdsc.boilerplate.springboot.shared.http.ApiResponse;
import com.gdsc.boilerplate.springboot.shared.http.error.InvalidSyntaxException;
import io.swagger.v3.oas.annotations.Operation;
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

    private final RegistrationUseCase registrationService;

    @PostMapping(
        value = "/register",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(operationId = "registrationRequest")
    public ResponseEntity<ApiResponse<RegistrationResponse>> registrationRequest(
        @Valid
        @RequestBody
        RegistrationRequest registrationRequest
    ) {
        if (!registrationRequest
            .password()
            .equals(registrationRequest.confirmPassword())) {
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
