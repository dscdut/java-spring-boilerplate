package com.gdsc.boilerplate.springboot.payment.momo.models;

public record HttpRequest(
    String method,
    String endpoint,
    String payload,
    String contentType
) {
    @Override
    public String toString() {
        return "HttpRequest[method=" + method + "]";
    }
}
