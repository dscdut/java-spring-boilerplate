package com.gdsc.boilerplate.springboot.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import com.gdsc.boilerplate.springboot.exceptions.ApiErrorResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import com.gdsc.boilerplate.springboot.dto.response.UserInfoResponse;
import com.gdsc.boilerplate.springboot.dto.response.ApiResponse;
import com.gdsc.boilerplate.springboot.dto.response.UpdateUserResponse;
import com.gdsc.boilerplate.springboot.dto.request.UserUpdateInformationRequest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import com.gdsc.boilerplate.springboot.security.dto.UserPrincipal;
import org.springframework.validation.annotation.Validated;

import com.gdsc.boilerplate.springboot.configuration.dto.PageDto;
import com.gdsc.boilerplate.springboot.service.UserService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Validated
@RequestMapping("/users")
public class User {

	final private UserService userService;


	@GetMapping
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Users returned"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid pagination", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
	public ResponseEntity<ApiResponse<PageDto<UserInfoResponse>>> filterUser(
			@Positive(message = "{greater_zero}") @RequestParam(name = "page_size", required = false, defaultValue = "${app.pagination.default-page-size}") Integer pageSize,

			@Positive(message = "{greater_zero}") @RequestParam(name = "page", required = false, defaultValue = "${app.pagination.default-page}") Integer page) {
		Pageable pageable = PageRequest.of(page - 1, pageSize);
		return ResponseEntity.status(HttpStatus.OK).body(new ApiResponse<>(userService.getPage(pageable)));
	}


	@PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "User updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email already exists", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
	public ResponseEntity<ApiResponse<UpdateUserResponse>> updateUser(
			@Valid @RequestBody UserUpdateInformationRequest request,
			@org.springframework.security.core.annotation.AuthenticationPrincipal UserPrincipal user) {
		final UpdateUserResponse updated = userService.updateInformationByUser(user.getId(), request);
		return ResponseEntity.ok(new ApiResponse<>(updated));
	}
}
