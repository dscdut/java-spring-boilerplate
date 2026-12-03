package com.gdsc.boilerplate.springboot.payment.momo.models;

import com.gdsc.boilerplate.springboot.payment.momo.enums.Language;

public record QueryStatusTransactionRequest(
    String partnerCode,
    String requestId,
    String orderId,
    Language lang,
    long startTime,
    String signature
) {
    public QueryStatusTransactionRequest(String signature) {
        this(
            null,
            null,
            null,
            Language.EN,
            System.currentTimeMillis(),
            signature
        );
    }

    public QueryStatusTransactionRequest(
        String partnerCode,
        String orderId,
        String requestId,
        Language lang,
        String signature
    ) {
        this(
            partnerCode,
            requestId,
            orderId,
            lang,
            System.currentTimeMillis(),
            signature
        );
    }

    @Override
    public String toString() {
        return (
            "QueryStatusTransactionRequest[orderId=" +
            orderId +
            ", requestId=" +
            requestId +
            "]"
        );
    }
}
