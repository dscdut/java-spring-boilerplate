package com.gdsc.boilerplate.springboot.exceptions;

public class PaymentGatewayException extends RuntimeException {

    private final Long localOrderId;

    public PaymentGatewayException() {
        this(null);
    }

    public PaymentGatewayException(Long localOrderId) {
        this.localOrderId = localOrderId;
    }

    public Long getLocalOrderId() {
        return localOrderId;
    }
}
