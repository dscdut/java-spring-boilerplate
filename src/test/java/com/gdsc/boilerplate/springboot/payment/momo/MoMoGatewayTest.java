package com.gdsc.boilerplate.springboot.payment.momo;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.gdsc.boilerplate.springboot.payment.momo.config.Environment;
import com.gdsc.boilerplate.springboot.payment.momo.config.MoMoEndpoint;
import com.gdsc.boilerplate.springboot.payment.momo.config.PartnerInfo;
import com.gdsc.boilerplate.springboot.payment.momo.enums.RequestType;
import com.gdsc.boilerplate.springboot.payment.momo.processor.CreateOrderMoMo;
import com.gdsc.boilerplate.springboot.payment.momo.processor.QueryTransactionStatus;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;

class MoMoGatewayTest {
    @Test
    void createsAndQueriesTheSameWalletPaymentWithSignedRequests() throws Exception {
        HttpServer gateway = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var requests = new ConcurrentHashMap<String, JsonNode>();
        var json = new ObjectMapper();
        gateway.createContext("/", exchange -> {
            try {
                String path = exchange.getRequestURI().getPath();
                requests.put(path, json.readTree(exchange.getRequestBody()));
                String response = path.equals("/create")
                        ? "{\"responseTime\":null,\"resultCode\":0,\"orderId\":\"order-1\",\"payUrl\":\"https://example.invalid/pay\"}"
                        : "{\"responseTime\":null,\"resultCode\":1000,\"orderId\":\"order-1\"}";
                byte[] body = response.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } finally {
                exchange.close();
            }
        });
        gateway.start();
        try {
            String url = "http://127.0.0.1:" + gateway.getAddress().getPort();
            var endpoints = new MoMoEndpoint(url, "/create", null, "/query", null, null, null, null, null);
            var partner = new PartnerInfo("partner", "access", "test-key",
                    "https://example.invalid/return", "https://example.invalid/notify", "Order");
            var env = new Environment(endpoints, partner, "test");

            var payment = CreateOrderMoMo.process(env, "order-1", "create-1", "50000", partner.getOrderInfo(),
                    partner.getReturnUrl(), partner.getNotifyUrl(), "", RequestType.CAPTURE_WALLET, true);
            assertThat(payment.responseTime()).isZero();
            assertThat(payment.toString()).doesNotContain("https://example.invalid/pay");
            assertThat(payment.payUrl()).isEqualTo("https://example.invalid/pay");
            var status = QueryTransactionStatus.process(env, payment.orderId(), "query-1");
            assertThat(status.responseTime()).isZero();
            assertThat(status.resultCode()).isEqualTo(1000);

            JsonNode create = requests.get("/create");
            assertThat(create.has("storeId")).isFalse();
            assertThat(create.has("partnerName")).isFalse();
            assertThat(create.path("requestType").asString()).isEqualTo("captureWallet");
            assertThat(create.path("amount").longValue()).isEqualTo(50000);
            assertThat(create.path("signature").asString())
                    .isEqualTo("e66cc9cf685cce96259be06e51ce7b860bc97b97dd3401683db78d9fa6a68008");
            JsonNode query = requests.get("/query");
            assertThat(query.path("orderId").asString()).isEqualTo("order-1");
            assertThat(query.path("signature").asString())
                    .isEqualTo("6dc61e9a68207e26b51f9f18f826bbd0c1faa519135caec8b5ddef2c4fbadb39");
        } finally {
            gateway.stop(0);
        }
    }
}
