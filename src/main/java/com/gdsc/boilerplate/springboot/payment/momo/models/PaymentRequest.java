package com.gdsc.boilerplate.springboot.payment.momo.models;

import com.gdsc.boilerplate.springboot.payment.momo.enums.Language;
import com.gdsc.boilerplate.springboot.payment.momo.enums.RequestType;

public record PaymentRequest(
    String partnerCode,
    String requestId,
    String orderId,
    Language lang,
    long startTime,
    String orderInfo,
    long amount,
    String partnerName,
    String subPartnerCode,
    RequestType requestType,
    String redirectUrl,
    String ipnUrl,
    String storeId,
    String extraData,
    String partnerClientId,
    Boolean autoCapture,
    Long orderGroupId,
    String signature
) {
    public PaymentRequest(
        String partnerCode,
        String orderId,
        String requestId,
        Language lang,
        String orderInfo,
        long amount,
        String partnerName,
        String subPartnerCode,
        RequestType requestType,
        String redirectUrl,
        String ipnUrl,
        String storeId,
        String extraData,
        String partnerClientId,
        Boolean autoCapture,
        Long orderGroupId,
        String signature
    ) {
        this(
            partnerCode,
            requestId,
            orderId,
            lang,
            System.currentTimeMillis(),
            orderInfo,
            amount,
            partnerName,
            subPartnerCode,
            requestType,
            redirectUrl,
            ipnUrl,
            storeId,
            extraData,
            partnerClientId,
            autoCapture,
            orderGroupId,
            signature
        );
    }

    @Override
    public String toString() {
        return (
            "PaymentRequest[orderId=" +
            orderId +
            ", requestId=" +
            requestId +
            "]"
        );
    }
}
