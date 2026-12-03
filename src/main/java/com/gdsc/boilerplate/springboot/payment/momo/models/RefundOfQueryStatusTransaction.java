package com.gdsc.boilerplate.springboot.payment.momo.models;

public record RefundOfQueryStatusTransaction(
    String orderId,
    Long amount,
    Integer resultCode,
    Long transId,
    Long createdTime
) {}
