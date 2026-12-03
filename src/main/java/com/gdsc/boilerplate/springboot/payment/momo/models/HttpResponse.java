package com.gdsc.boilerplate.springboot.payment.momo.models;

import okhttp3.Headers;

public record HttpResponse(int status, String data, Headers headers) {
    @Override
    public String toString() {
        return "HttpResponse[status=" + status + "]";
    }
}
