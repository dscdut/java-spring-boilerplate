package com.gdsc.boilerplate.springboot.controller;

import com.gdsc.boilerplate.springboot.dto.response.ApiResponse;
import com.gdsc.boilerplate.springboot.exceptions.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.exceptions.InvalidSyntaxException;
import com.gdsc.boilerplate.springboot.security.dto.LoginRequest;
import com.gdsc.boilerplate.springboot.security.dto.LoginResponse;
import com.gdsc.boilerplate.springboot.security.dto.RegistrationRequest;
import com.gdsc.boilerplate.springboot.security.dto.RegistrationResponse;
import com.gdsc.boilerplate.springboot.security.jwt.JwtTokenService;
import com.gdsc.boilerplate.springboot.service.UserService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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
public class Authentication {

    private final JwtTokenService jwtTokenService;

    private final UserService userService;

    @PostMapping(
        value = "/login",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE
    )
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "Login successful"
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
            description = "Invalid credentials",
            content = @Content(
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        ),
    })
    public ResponseEntity<ApiResponse<LoginResponse>> loginRequest(
        @Valid @RequestBody LoginRequest loginRequest
    ) {
        final LoginResponse loginResponse = jwtTokenService.getLoginResponse(
            loginRequest
        );
        return ResponseEntity.ok(new ApiResponse<>(loginResponse));
    }

    @PostMapping(
        value = "/register",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE
    )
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
    public ResponseEntity<
        ApiResponse<RegistrationResponse>
    > registrationRequest(
        @Valid @RequestBody RegistrationRequest registrationRequest
    ) {
        if (
            !registrationRequest
                .password()
                .equals(registrationRequest.confirmPassword())
        ) {
            throw new InvalidSyntaxException("confirm_password", "MISMATCH");
        }

        final RegistrationResponse registrationResponse =
            userService.registration(registrationRequest);

        return ResponseEntity.status(HttpStatus.CREATED).body(
            new ApiResponse<>(registrationResponse)
        );
    }
}
