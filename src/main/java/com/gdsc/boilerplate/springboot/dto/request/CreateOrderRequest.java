package com.gdsc.boilerplate.springboot.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record CreateOrderRequest(
    @NotBlank(message = "{customer_name_not_blank}")
    @JsonProperty("customer_name")
    String customerName,
    @NotBlank(message = "{customer_phone_not_blank}")
    @JsonProperty("customer_phone")
    String customerPhone,
    @NotNull(message = "{amount_not_null}")
    @Positive(message = "{greater_zero}")
    Long amount,
    @NotBlank(message = "{currency_not_blank}")
    String currency,
    @NotNull(message = "{payment_method_id_not_null}")
    @JsonProperty("payment_method_id")
    Long paymentMethodId
) {
    @Override
    public String toString() {
        return (
            "CreateOrderRequest[amount=" +
            amount +
            ", currency=" +
            currency +
            ", paymentMethodId=" +
            paymentMethodId +
            "]"
        );
    }
}
