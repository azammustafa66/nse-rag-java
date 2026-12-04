package gateway;

import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutingTest {
    static final AtomicInteger calls = new AtomicInteger();
    static final HttpServer backend = createBackend();
    @LocalServerPort int port;
    @Autowired CircuitBreakerRegistry breakers;

    static HttpServer createBackend() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8, Thread.ofPlatform().daemon().factory()));
            server.createContext("/", exchange -> {
                calls.incrementAndGet();
                var path = exchange.getRequestURI().getPath();
                if (path.equals("/api/disconnect")) { exchange.close(); return; }
                int status = path.equals("/api/error") ? 500 : path.equals("/api/business-error") ? 502 : path.equals("/api/pending") ? 202 : 200;
                String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                byte[] response = (exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + request).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/plain");
                exchange.sendResponseHeaders(status, response.length);
                exchange.getResponseBody().write(response);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException ex) { throw new RuntimeException(ex); }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) {
        properties.add("spring.cloud.discovery.client.simple.instances.api-service[0].uri",
                () -> "http://127.0.0.1:" + backend.getAddress().getPort());
        properties.add("eureka.client.enabled", () -> "false");
    }
    @BeforeEach void reset() { calls.set(0); breakers.circuitBreaker("apiService").reset(); }
    @AfterAll static void stop() { backend.stop(0); }

    HttpResponse<String> send(String path, boolean post) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(java.time.Duration.ofSeconds(8));
        if (post) builder.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{\"question\":\"revenue\"}"));
        else builder.GET();
        return HttpClient.newHttpClient().send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void forwardsPathsQueriesAndBodies() throws Exception {
        var get = send("/api/reports/AAPL?year=2025", false);
        assertEquals(200, get.statusCode());
        assertEquals("GET /api/reports/AAPL?year=2025 ", get.body());
        var ask = send("/ask", true);
        assertEquals(200, ask.statusCode());
        assertEquals("POST /ask {\"question\":\"revenue\"}", ask.body());
        var jobs = send("/api/report-jobs", true);
        assertEquals(200, jobs.statusCode());
        assertTrue(jobs.body().startsWith("POST /api/report-jobs"));
    }

    @Test void preservesExpectedBusinessErrors() throws Exception {
        assertEquals(502, send("/api/business-error", false).statusCode());
        assertEquals(202, send("/api/pending", false).statusCode());
        assertEquals(404, send("/unknown", false).statusCode());
    }

    @Test void returnsFallbackWhenConnectionFails() throws Exception {
        var response = send("/api/disconnect", false);
        assertEquals(503, response.statusCode());
        assertTrue(response.body().contains("temporarily unavailable"));
    }

    @Test void opensCircuitAfterUpstreamFailures() throws Exception {
        for (int i = 0; i < 5; i++) assertEquals(500, send("/api/error", false).statusCode());
        int count = calls.get();
        var response = send("/api/reports/AAPL", false);
        assertEquals(503, response.statusCode());
        assertTrue(response.body().contains("temporarily unavailable"));
        assertEquals(count, calls.get());
    }
}
