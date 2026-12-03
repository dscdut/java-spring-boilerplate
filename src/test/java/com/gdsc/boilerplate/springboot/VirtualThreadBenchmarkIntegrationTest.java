package com.gdsc.boilerplate.springboot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import com.zaxxer.hikari.HikariDataSource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///virtual_thread_benchmark",
        "spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.hikari.maximum-pool-size=16",
        "spring.datasource.hikari.minimum-idle=16",
        "jwt.secretKey=test-only-signing-key-for-integration-tests"
})
@AutoConfigureRestTestClient
@Import(com.gdsc.g17benchmark.BenchmarkController.class)
class VirtualThreadBenchmarkIntegrationTest {
    private static final int WORKERS = 32;
    private static final int REQUESTS_PER_WORKER = 64;
    private static final int WARMUP_PER_WORKER = 10;
    private static final int DATASET_SIZE = 1_000;

    @Autowired RestTestClient http;
    @Autowired JdbcTemplate database;
    @Autowired HikariDataSource pool;
    @LocalServerPort int port;
    @Value("${spring.threads.virtual.enabled:true}") boolean virtualThreadsEnabled;

    @Test
    void measuresEmbeddedServletRequestsAndPostgresPoolAcquisition() throws Exception {
        String token = registerAndGetToken();
        seedDataset();
        assertThat(pool.getMaximumPoolSize()).isEqualTo(16);
        assertThat(pool.getMinimumIdle()).isEqualTo(16);
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            ConcurrentLinkedQueue<Long> measuredLatencies = new ConcurrentLinkedQueue<>();
            ConcurrentLinkedQueue<Long> acquisitionTimes = new ConcurrentLinkedQueue<>();

            runRequests(client, token, WARMUP_PER_WORKER, null, null);

            long started = System.nanoTime();
            runRequests(client, token, REQUESTS_PER_WORKER, measuredLatencies, acquisitionTimes);
            double elapsedSeconds = (System.nanoTime() - started) / 1_000_000_000.0;
            List<Long> sortedLatencies = new ArrayList<>(measuredLatencies);
            Collections.sort(sortedLatencies);
            assertThat(sortedLatencies).hasSize(WORKERS * REQUESTS_PER_WORKER);
            assertThat(acquisitionTimes).hasSize(WORKERS * REQUESTS_PER_WORKER);
            double requestsPerSecond = sortedLatencies.size() / elapsedSeconds;
            double p95Millis = sortedLatencies.get((int) Math.ceil(sortedLatencies.size() * 0.95) - 1) / 1_000_000.0;
            double averageAcquisitionMillis = acquisitionTimes.stream().mapToLong(Long::longValue).average().orElseThrow() / 1_000_000.0;

            System.out.printf("virtual=%s, requests=%d, concurrency=%d, req/s=%.2f, p95_http_ms=%.3f, avg_hikari_acquire_ms=%.3f%n",
                    virtualThreadsEnabled, measuredLatencies.size(), WORKERS, requestsPerSecond, p95Millis, averageAcquisitionMillis);
        }
    }

    private void runRequests(HttpClient client, String token, int requestsPerWorker, ConcurrentLinkedQueue<Long> latencies,
                             ConcurrentLinkedQueue<Long> acquisitionTimes) throws Exception {
        try (var executor = Executors.newFixedThreadPool(WORKERS)) {
            List<Callable<Void>> tasks = new ArrayList<>(WORKERS);
            for (int worker = 0; worker < WORKERS; worker++) {
                int workerId = worker;
                tasks.add(() -> {
                    for (int requestNumber = 0; requestNumber < requestsPerWorker; requestNumber++) {
                        int id = (workerId * requestsPerWorker + requestNumber) % DATASET_SIZE + 1;
                        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/g17-benchmark/" + id))
                                .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + token).GET().build();
                        long started = System.nanoTime();
                        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                        long latency = System.nanoTime() - started;
                        assertThat(response.statusCode()).isEqualTo(200);
                        String[] body = response.body().split("\\|", 3);
                        assertThat(Boolean.parseBoolean(body[0])).isEqualTo(virtualThreadsEnabled);
                        assertThat(body[2]).isEqualTo(String.format("payload-%04d", id));
                        if (latencies != null) {
                            latencies.add(latency);
                            acquisitionTimes.add(Long.parseLong(body[1]));
                        }
                    }
                    return null;
                });
            }
            executor.invokeAll(tasks).forEach(future -> {
                try {
                    future.get();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            executor.shutdown();
            assertThat(executor.awaitTermination(1, TimeUnit.MINUTES)).isTrue();
        }
    }

    private String registerAndGetToken() {
        String email = "g17-benchmark-" + System.nanoTime() + "@example.test";
        http.post().uri("/auth/register").body(Map.of("email", email, "full_name", "Benchmark",
                "password", "Example123", "confirm_password", "Example123")).exchange().expectStatus().isCreated();
        JsonNode response = http.post().uri("/auth/login").body(Map.of("email", email, "password", "Example123"))
                .exchange().expectStatus().isOk().expectBody(JsonNode.class).returnResult().getResponseBody();
        return response.get("data").get("token").asString();
    }

    private void seedDataset() {
        database.execute("create table if not exists g17_benchmark_dataset (id integer primary key, payload text not null)");
        database.update("delete from g17_benchmark_dataset");
        for (int id = 1; id <= DATASET_SIZE; id++) {
            database.update("insert into g17_benchmark_dataset (id, payload) values (?, ?)", id,
                    String.format("payload-%04d", id));
        }
    }

}
