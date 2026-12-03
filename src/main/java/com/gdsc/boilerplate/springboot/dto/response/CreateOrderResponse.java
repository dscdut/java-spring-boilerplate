package com.gdsc.boilerplate.springboot.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CreateOrderResponse(
    @JsonProperty("order_id") Long orderId,
    @JsonProperty("payment_order_id") String paymentOrderId,
    String status,
    Long amount,
    @JsonProperty("payment_method_name") String paymentMethodName,
    @JsonProperty("payment_url") String paymentUrl) {}
