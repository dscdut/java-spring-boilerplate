package com.gdsc.boilerplate.springboot.controller;

import com.gdsc.boilerplate.springboot.dto.request.CreateOrderRequest;
import com.gdsc.boilerplate.springboot.dto.response.CreateOrderResponse;
import com.gdsc.boilerplate.springboot.dto.response.PaymentStatusResponse;
import com.gdsc.boilerplate.springboot.dto.response.OrderInfoResponse;
import com.gdsc.boilerplate.springboot.dto.response.ApiResponse;
import com.gdsc.boilerplate.springboot.exceptions.ApiErrorResponse;
import com.gdsc.boilerplate.springboot.security.dto.UserPrincipal;
import com.gdsc.boilerplate.springboot.service.OrderService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@ConditionalOnProperty(prefix = "payment.momo", name = "enabled", havingValue = "true")
@RequestMapping("/api/orders")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class OrderController {

  private final OrderService orderService;

  @PostMapping
  @PreAuthorize("hasAuthority('MEMBER')")
  @io.swagger.v3.oas.annotations.responses.ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Order created"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502", description = "Gateway failure. If Location is present, reconcile the original order with PUT.",
          headers = @io.swagger.v3.oas.annotations.headers.Header(name = "Location",
              description = "Owner's status route for an uncertain order", schema = @Schema(type = "string")), content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<ApiResponse<CreateOrderResponse>> createOrder(
      @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal userPrincipal,
      @Valid @RequestBody CreateOrderRequest createOrderRequest)
      throws Exception {
    return ResponseEntity.ok(new ApiResponse<>(orderService.createOrder(userPrincipal.getId(), createOrderRequest)));
  }

  @PutMapping("/payments/{orderId}/capture")
  @PreAuthorize("hasAuthority('MEMBER')")
  @io.swagger.v3.oas.annotations.responses.ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Payment status returned"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Order not found", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "502", description = "The payment gateway could not complete the request", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<ApiResponse<PaymentStatusResponse>> updateStatusOrder(
      @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal userPrincipal,
      @PathVariable Long orderId)
      throws Exception {
    return ResponseEntity.ok(new ApiResponse<>(orderService.updateStatusOrder(orderId, userPrincipal.getId())));
  }

  @GetMapping("/payments/{orderId}/capture")
  @PreAuthorize("hasAuthority('MEMBER')")
  @io.swagger.v3.oas.annotations.responses.ApiResponses({
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Order returned"),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
      @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Order not found", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<ApiResponse<OrderInfoResponse>> getOrder(
      @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal userPrincipal,
      @PathVariable Long orderId) {
    return ResponseEntity.ok(new ApiResponse<>(orderService.getOrderById(orderId, userPrincipal.getId())));
  }
}
