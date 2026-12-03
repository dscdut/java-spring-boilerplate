package com.gdsc.boilerplate.springboot.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OrderInfoResponse(String status, Long amount, String paymentMethodName, String paymentOrderId, String currency) {}
