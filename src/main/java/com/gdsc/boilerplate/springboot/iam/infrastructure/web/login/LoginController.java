package com.gdsc.boilerplate.springboot.iam.infrastructure.web.login;

import com.gdsc.boilerplate.springboot.iam.application.usecase.LoginUseCase;
import com.gdsc.boilerplate.springboot.shared.http.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
public class LoginController {

    private final LoginUseCase loginService;

    @PostMapping(
        value = "/login",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(operationId = "loginRequest")
    public ResponseEntity<ApiResponse<LoginResponse>> loginRequest(
        @Valid
        @RequestBody
        LoginRequest loginRequest
    ) {
        final String token = loginService.login(
            loginRequest.email(),
            loginRequest.password()
        );
        return ResponseEntity.ok(new ApiResponse<>(new LoginResponse(token)));
    }
}
