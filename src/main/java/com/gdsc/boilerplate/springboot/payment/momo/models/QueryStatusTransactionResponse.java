package com.gdsc.boilerplate.springboot.payment.momo.models;

import java.util.List;

public record QueryStatusTransactionResponse(
    Long responseTime,
    String message,
    String partnerCode,
    String orderId,
    Integer resultCode,
    String requestId,
    String metaData,
    List<RefundOfQueryStatusTransaction> refundTrans,
    Long amount,
    String partnerUserId,
    Long transId,
    String extraData,
    String payType
) {
    public QueryStatusTransactionResponse {
        responseTime = responseTime == null ? 0L : responseTime;
    }

    public QueryStatusTransactionResponse(
        String requestId,
        String metaData,
        List<RefundOfQueryStatusTransaction> refundTrans,
        Long amount,
        String partnerUserId,
        Long transId,
        String extraData,
        String payType
    ) {
        this(
            System.currentTimeMillis(),
            null,
            null,
            null,
            null,
            requestId,
            metaData,
            refundTrans,
            amount,
            partnerUserId,
            transId,
            extraData,
            payType
        );
    }

    @Override
    public String toString() {
        return (
            "QueryStatusTransactionResponse[orderId=" +
            orderId +
            ", resultCode=" +
            resultCode +
            "]"
        );
    }
}
