package com.gdsc.boilerplate.springboot.payment.momo.models;

public record PaymentResponse(
    Long responseTime,
    String message,
    String partnerCode,
    String orderId,
    Integer resultCode,
    String requestId,
    Long amount,
    String payUrl,
    String shortLink,
    String deeplink,
    String qrCodeUrl,
    String deeplinkWebInApp,
    Long transId,
    String applink,
    String partnerClientId,
    String bindingUrl,
    String deeplinkMiniApp
) {
    public PaymentResponse {
        responseTime = responseTime == null ? 0L : responseTime;
    }

    public PaymentResponse(Integer resultCode, String message) {
        this(
            System.currentTimeMillis(),
            message,
            null,
            null,
            resultCode,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null
        );
    }

    @Override
    public String toString() {
        return (
            "PaymentResponse[orderId=" +
            orderId +
            ", resultCode=" +
            resultCode +
            "]"
        );
    }
}
