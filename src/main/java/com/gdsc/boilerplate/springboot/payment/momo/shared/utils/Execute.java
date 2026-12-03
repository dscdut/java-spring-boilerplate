package com.gdsc.boilerplate.springboot.payment.momo.shared.utils;

import com.gdsc.boilerplate.springboot.payment.momo.models.HttpRequest;
import com.gdsc.boilerplate.springboot.payment.momo.models.HttpResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.Buffer;

@Slf4j
public class Execute {

    private final OkHttpClient client;

    public Execute() {
        this(Duration.ofSeconds(5), Duration.ofSeconds(30));
    }

    public Execute(Duration connect, Duration read) {
        if (
            connect.isNegative() ||
            connect.isZero() ||
            read.isNegative() ||
            read.isZero() ||
            connect.toMillis() == 0 ||
            read.toMillis() == 0
        ) throw new IllegalArgumentException("MoMo timeouts must be positive");
        this.client = new OkHttpClient.Builder()
            .connectTimeout(connect.toMillis(), TimeUnit.MILLISECONDS)
            .readTimeout(read.toMillis(), TimeUnit.MILLISECONDS)
            .callTimeout(read.toMillis(), TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .build();
    }

    public HttpResponse sendToMoMo(String endpoint, String payload) {
        try {
            HttpRequest httpRequest = new HttpRequest(
                "POST",
                endpoint,
                payload,
                "application/json"
            );

            Request request = createRequest(httpRequest);

            log.debug("Sending MoMo request to {}", httpRequest.endpoint());

            try (Response result = client.newCall(request).execute()) {
                var body = result.body();
                return new HttpResponse(
                    result.code(),
                    body == null ? "" : body.string(),
                    result.headers()
                );
            }
        } catch (Exception e) {
            log.warn("MoMo request failed: {}", e.getClass().getSimpleName());
        }

        return null;
    }

    public static Request createRequest(HttpRequest request) {
        RequestBody body = RequestBody.create(
            MediaType.get(request.contentType()),
            request.payload()
        );
        return new Request.Builder()
            .method(request.method(), body)
            .url(request.endpoint())
            .build();
    }

    public String getBodyAsString(Request request) throws IOException {
        Buffer buffer = new Buffer();
        RequestBody body = request.body();
        body.writeTo(buffer);
        return buffer.readUtf8();
    }
}
