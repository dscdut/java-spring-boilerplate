package com.gdsc.boilerplate.springboot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.gdsc.boilerplate.springboot.repository.OrderRepository;
import com.gdsc.boilerplate.springboot.model.enums.PaymentStatus;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///momo_e2e",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "payment.momo.enabled=true",
        "payment.momo.partner-code=e2e-partner",
        "payment.momo.access-key=e2e-access",
        "payment.momo.secret-key=e2e-secret",
        "payment.momo.return-url=https://merchant.invalid/return",
        "payment.momo.notify-url=https://merchant.invalid/notify",
        "payment.momo.read-timeout=900ms",
        "jwt.secretKey=test-only-signing-key-for-integration-tests"
})
@AutoConfigureRestTestClient
class MoMoHttpPostgresEndToEndTest {
    private static final String SECRET = "e2e-secret";
    private static final String PARTNER = "e2e-partner";
    private static final String ACCESS = "e2e-access";
    private static final ExecutorService GATEWAY_EXECUTOR = Executors.newCachedThreadPool();
    private static final HttpServer GATEWAY = startGateway();
    private static final List<Outbound> OUTBOUND = new CopyOnWriteArrayList<>();
    private static final AtomicInteger CREATE_CALLS = new AtomicInteger();
    private static final AtomicInteger QUERY_CALLS = new AtomicInteger();
    private static final AtomicReference<CreateReply> CREATE_REPLY = new AtomicReference<>(CreateReply.ok());
    private static final BlockingQueue<QueryReply> QUERY_REPLIES = new LinkedBlockingQueue<>();
    private static volatile CountDownLatch delayedQuerySeen;
    private static volatile CountDownLatch releaseDelayedQuery;

    @Autowired RestTestClient http;
    @Autowired JdbcTemplate database;
    @Autowired OrderRepository orders;

    @DynamicPropertySource
    static void gatewayUrl(DynamicPropertyRegistry properties) {
        properties.add("payment.momo.base-url", () -> "http://127.0.0.1:" + GATEWAY.getAddress().getPort());
    }

    @BeforeAll static void clearFixture() { resetGateway(); }
    @AfterAll static void stopGateway() { GATEWAY.stop(0); GATEWAY_EXECUTOR.shutdownNow(); }

    @Test
    void realHttpAndPostgresPaymentFlowMaintainsOwnershipAndMonotonicPaidState() throws Exception {
        String owner = token("owner");
        String other = token("other");
        int initialOrders = orderCount();

        for (Map<String, Object> invalid : List.of(
                order(999L, "VND"), order(50_000_001L, "VND"), order(1000L, "USD"))) {
            http.post().uri("/api/orders").headers(h -> h.setBearerAuth(owner)).body(invalid).exchange()
                    .expectStatus().isBadRequest();
        }
        assertThat(CREATE_CALLS.get()).isZero();
        assertThat(orderCount()).isEqualTo(initialOrders);

        String first = create(owner);
        long firstId = responseOrderId(first);
        String missing = error(http.put().uri(capturePath(Long.MAX_VALUE)).headers(h -> h.setBearerAuth(owner))
                .exchange().expectStatus().isNotFound());
        String foreign = error(http.put().uri(capturePath(firstId)).headers(h -> h.setBearerAuth(other))
                .exchange().expectStatus().isNotFound());
        assertThat(foreign).isEqualTo(missing);
        String foreignRead = error(http.get().uri(capturePath(firstId)).headers(h -> h.setBearerAuth(other))
                .exchange().expectStatus().isNotFound());
        String missingRead = error(http.get().uri(capturePath(Long.MAX_VALUE)).headers(h -> h.setBearerAuth(other))
                .exchange().expectStatus().isNotFound());
        assertThat(foreignRead).isEqualTo(missingRead);
        assertThat(QUERY_CALLS.get()).isZero();
        assertThat(orderCount()).isEqualTo(initialOrders + 1);

        QUERY_REPLIES.add(QueryReply.code(1000));
        status(owner, firstId, "UNPAID");
        assertThat(dbStatus(firstId)).isEqualTo("UNPAID");
        QUERY_REPLIES.add(QueryReply.code(9000));
        status(owner, firstId, "PAID");
        int queriesAfterPaid = QUERY_CALLS.get();
        status(owner, firstId, "PAID");
        assertThat(QUERY_CALLS.get()).isEqualTo(queriesAfterPaid);
        Long ownerId = database.queryForObject("select user_id from orders where id = ?", Long.class, firstId);
        assertThat(orders.removeDeclinedIntent(firstId, ownerId, PaymentStatus.UNPAID)).isZero();
        assertThat(dbStatus(firstId)).isEqualTo("PAID");

        for (QueryReply mismatch : List.of(QueryReply.wrongId(), QueryReply.wrongAmount())) {
            long unpaid = responseOrderId(create(owner));
            QUERY_REPLIES.add(mismatch);
            http.put().uri(capturePath(unpaid)).headers(h -> h.setBearerAuth(owner)).exchange()
                    .expectStatus().isEqualTo(502);
            assertThat(dbStatus(unpaid)).isEqualTo("UNPAID");
        }

        CREATE_REPLY.set(CreateReply.timeoutReply());
        int callsBeforeTimeout = CREATE_CALLS.get();
        var timeout = http.post().uri("/api/orders").headers(h -> h.setBearerAuth(owner)).body(order(1000L, "VND"))
                .exchange().expectStatus().isEqualTo(502).expectBody().returnResult();
        String location = timeout.getResponseHeaders().getFirst(HttpHeaders.LOCATION);
        assertThat(location).isNotBlank().contains("/api/orders/payments/").endsWith("/capture");
        long recoveredId = Long.parseLong(location.substring(location.indexOf("/payments/") + "/payments/".length(),
                location.length() - "/capture".length()));
        assertThat(orderCount()).isEqualTo(initialOrders + 4);
        assertThat(CREATE_CALLS.get()).isEqualTo(callsBeforeTimeout + 1);
        CREATE_REPLY.set(CreateReply.ok());
        QUERY_REPLIES.add(QueryReply.code(7000));
        http.put().uri(location).headers(h -> h.setBearerAuth(owner)).exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.data.status").isEqualTo("UNPAID");
        assertThat(CREATE_CALLS.get()).isEqualTo(callsBeforeTimeout + 1);
        assertThat(dbStatus(recoveredId)).isEqualTo("UNPAID");
        QUERY_REPLIES.add(QueryReply.code(9000));
        status(owner, recoveredId, "PAID");
        assertThat(dbStatus(recoveredId)).isEqualTo("PAID");
        assertThat(CREATE_CALLS.get()).isEqualTo(callsBeforeTimeout + 1);

        long concurrentId = responseOrderId(create(owner));
        delayedQuerySeen = new CountDownLatch(1);
        releaseDelayedQuery = new CountDownLatch(1);
        QUERY_REPLIES.add(QueryReply.delayed(1000));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> oldPending = executor.submit(() -> http.put().uri(capturePath(concurrentId))
                    .headers(h -> h.setBearerAuth(owner)).exchange().expectStatus().isOk()
                    .expectBody(tools.jackson.databind.JsonNode.class).returnResult().getResponseBody()
                    .at("/data/status").asString());
            assertThat(delayedQuerySeen.await(3, TimeUnit.SECONDS)).isTrue();
            QUERY_REPLIES.add(QueryReply.code(0));
            status(owner, concurrentId, "PAID");
            releaseDelayedQuery.countDown();
            assertThat(oldPending.get(3, TimeUnit.SECONDS)).isEqualTo("PAID");
        } finally {
            releaseDelayedQuery.countDown();
            executor.shutdownNow();
        }
        assertThat(dbStatus(concurrentId)).isEqualTo("PAID");

        assertThat(OUTBOUND).isNotEmpty();
        assertThat(OUTBOUND).allSatisfy(request -> assertThat(request.signatureValid())
                .as("independent ordered HMAC for " + request.path()).isTrue());
        assertThat(OUTBOUND).filteredOn(r -> r.path().equals("/v2/gateway/api/create")).hasSize(CREATE_CALLS.get());
        assertThat(OUTBOUND).filteredOn(r -> r.path().equals("/v2/gateway/api/query")).hasSize(QUERY_CALLS.get());
    }

    private String token(String prefix) {
        String email = prefix + "-" + System.nanoTime() + "@example.test";
        String password = "Example123";
        http.post().uri("/auth/register").body(Map.of("email", email, "full_name", prefix,
                "password", password, "confirm_password", password)).exchange().expectStatus().isCreated();
        return http.post().uri("/auth/login").body(Map.of("email", email, "password", password)).exchange()
                .expectStatus().isOk().expectBody(tools.jackson.databind.JsonNode.class).returnResult()
                .getResponseBody().at("/data/token").asString();
    }

    private String create(String token) {
        tools.jackson.databind.JsonNode body = http.post().uri("/api/orders").headers(h -> h.setBearerAuth(token))
                .body(order(1000L, "VND")).exchange().expectStatus().isOk()
                .expectBody(tools.jackson.databind.JsonNode.class).returnResult().getResponseBody();
        assertThat(body.at("/data/payment_url").asString()).isEqualTo("https://gateway.invalid/pay");
        return body.at("/data/payment_order_id").asString();
    }

    private long responseOrderId(String paymentOrderId) {
        return database.queryForObject("select id from orders where payment_order_id = ?", Long.class, paymentOrderId);
    }

    private void status(String token, long id, String expected) {
        http.put().uri(capturePath(id)).headers(h -> h.setBearerAuth(token)).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.data.status").isEqualTo(expected);
    }

    private String error(org.springframework.test.web.servlet.client.RestTestClient.ResponseSpec response) {
        return response.expectBody(tools.jackson.databind.JsonNode.class).returnResult().getResponseBody()
                .at("/error/code").asString();
    }

    private int orderCount() { return database.queryForObject("select count(*) from orders", Integer.class); }
    private String dbStatus(long id) { return database.queryForObject("select payment_status from orders where id = ?", String.class, id); }
    private static String capturePath(long id) { return "/api/orders/payments/" + id + "/capture"; }
    private static Map<String, Object> order(long amount, String currency) {
        return Map.of("customer_name", "Test Buyer", "customer_phone", "0900000000", "amount", amount,
                "currency", currency, "payment_method_id", 2);
    }

    private static HttpServer startGateway() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(GATEWAY_EXECUTOR);
            server.createContext("/v2/gateway/api/create", exchange -> handle(exchange, true));
            server.createContext("/v2/gateway/api/query", exchange -> handle(exchange, false));
            server.start();
            return server;
        } catch (IOException e) { throw new ExceptionInInitializerError(e); }
    }

    private static void resetGateway() {
        OUTBOUND.clear(); CREATE_CALLS.set(0); QUERY_CALLS.set(0);
        CREATE_REPLY.set(CreateReply.ok()); QUERY_REPLIES.clear();
    }

    private static void handle(HttpExchange exchange, boolean create) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        JsonObject json = new JsonParser().parse(body).getAsJsonObject();
        String path = exchange.getRequestURI().getPath();
        boolean valid = create ? validCreate(json) : validQuery(json);
        OUTBOUND.add(new Outbound(path, valid));
        if (create) CREATE_CALLS.incrementAndGet(); else QUERY_CALLS.incrementAndGet();
        if (!valid) { send(exchange, 400, "{}"); return; }
        if (create) {
            CreateReply reply = CREATE_REPLY.get();
            if (reply.timeout()) {
                try { Thread.sleep(1_500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                send(exchange, 200, createJson(json, CreateReply.ok()));
            } else send(exchange, 200, createJson(json, reply));
        } else {
            QueryReply reply;
            try { reply = QUERY_REPLIES.poll(3, TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); send(exchange, 500, "{}"); return; }
            if (reply == null) { send(exchange, 500, "{}"); return; }
            if (reply.delay()) {
                delayedQuerySeen.countDown();
                try { releaseDelayedQuery.await(3, TimeUnit.SECONDS); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            send(exchange, 200, queryJson(json, reply));
        }
    }

    private static boolean validCreate(JsonObject j) {
        String order = j.get("orderId").getAsString(), amount = j.get("amount").getAsString();
        String canonical = "accessKey=" + ACCESS + "&amount=" + amount + "&extraData=" + j.get("extraData").getAsString()
                + "&ipnUrl=" + j.get("ipnUrl").getAsString() + "&orderId=" + order
                + "&orderInfo=" + j.get("orderInfo").getAsString() + "&partnerCode=" + j.get("partnerCode").getAsString()
                + "&redirectUrl=" + j.get("redirectUrl").getAsString() + "&requestId=" + j.get("requestId").getAsString()
                + "&requestType=" + j.get("requestType").getAsString();
        return PARTNER.equals(j.get("partnerCode").getAsString()) && hmac(canonical).equals(j.get("signature").getAsString());
    }

    private static boolean validQuery(JsonObject j) {
        String canonical = "accessKey=" + ACCESS + "&orderId=" + j.get("orderId").getAsString()
                + "&partnerCode=" + j.get("partnerCode").getAsString() + "&requestId=" + j.get("requestId").getAsString();
        return PARTNER.equals(j.get("partnerCode").getAsString()) && hmac(canonical).equals(j.get("signature").getAsString());
    }

    private static String hmac(String canonical) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static String createJson(JsonObject request, CreateReply reply) {
        JsonObject response = new JsonObject();
        response.addProperty("partnerCode", PARTNER);
        response.addProperty("orderId", reply.badOrderId() ? "wrong-id" : request.get("orderId").getAsString());
        response.addProperty("requestId", request.get("requestId").getAsString());
        response.addProperty("amount", reply.badAmount() ? 1001 : request.get("amount").getAsLong());
        response.addProperty("resultCode", 0); response.addProperty("message", "Success"); response.addProperty("payUrl", "https://gateway.invalid/pay");
        return response.toString();
    }

    private static String queryJson(JsonObject request, QueryReply reply) {
        JsonObject response = new JsonObject();
        response.addProperty("partnerCode", PARTNER);
        response.addProperty("orderId", reply.badOrderId() ? "wrong-id" : request.get("orderId").getAsString());
        response.addProperty("requestId", request.get("requestId").getAsString());
        response.addProperty("amount", reply.badAmount() ? 1001 : 1000);
        response.addProperty("resultCode", reply.code()); response.addProperty("message", "fixture");
        return response.toString();
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) { out.write(bytes); }
    }

    private record Outbound(String path, boolean signatureValid) { }
    private record CreateReply(boolean timeout, boolean badOrderId, boolean badAmount) {
        static CreateReply ok() { return new CreateReply(false, false, false); }
        static CreateReply timeoutReply() { return new CreateReply(true, false, false); }
    }
    private record QueryReply(int code, boolean delay, boolean badOrderId, boolean badAmount) {
        static QueryReply code(int code) { return new QueryReply(code, false, false, false); }
        static QueryReply delayed(int code) { return new QueryReply(code, true, false, false); }
        static QueryReply wrongId() { return new QueryReply(0, false, true, false); }
        static QueryReply wrongAmount() { return new QueryReply(0, false, false, true); }
    }
}
