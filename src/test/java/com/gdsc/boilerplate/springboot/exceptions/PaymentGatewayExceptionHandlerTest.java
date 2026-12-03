package com.gdsc.boilerplate.springboot.exceptions;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentGatewayExceptionHandlerTest {
    @Test
    void returnsGenericBadGatewayErrorShape() {
        var response = new GlobalControllerExceptionHandler().upstream(new PaymentGatewayException());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody().error().code()).isEqualTo("PAYMENT_GATEWAY_ERROR");
        assertThat(response.getBody().error().message()).isNotBlank();
    }
}
