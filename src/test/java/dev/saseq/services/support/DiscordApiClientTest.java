package dev.saseq.services.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DiscordApiClientTest {
    private HttpServer server;
    private final List<Duration> sleeps = new ArrayList<>();

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void sendsBotAuthorizationWithoutLeakingToken() throws Exception {
        String token = "super-secret-token";
        startServer(exchange -> {
            assertThat(exchange.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bot " + token);
            respond(exchange, 200, "{\"ok\":true}", Map.of());
        });

        DiscordApiResponse response = client(token).request("GET", "/test", Map.of(), null, null);

        assertThat(response.body()).doesNotContain(token);
        assertThat(response.jsonBody().get("ok").asBoolean()).isTrue();
    }

    @Test
    void redactsTokenFromNonJsonErrorBodyAndExceptionMessage() throws Exception {
        String token = "super-secret-token";
        startServer(exchange -> respond(exchange, 500, "proxy echoed Bot " + token, Map.of()));

        assertThatThrownBy(() -> client(token).request("GET", "/error", Map.of(), null, null))
                .isInstanceOf(DiscordApiException.class)
                .hasMessageNotContaining(token)
                .satisfies(error -> assertThat(((DiscordApiException) error).getResponseBody()).doesNotContain(token));
    }

    @Test
    void encodesAuditLogReason() throws Exception {
        startServer(exchange -> {
            assertThat(exchange.getRequestHeaders().getFirst("X-Audit-Log-Reason")).isEqualTo("hello%20world%2Ftest");
            respond(exchange, 204, "", Map.of());
        });

        client("token").request("DELETE", "/test", Map.of(), null, "hello world/test");
    }

    @Test
    void retriesRateLimitedRequestOnceAfterRetryAfter() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        startServer(exchange -> {
            if (calls.incrementAndGet() == 1) {
                respond(exchange, 429, "{\"message\":\"rate limited\",\"retry_after\":0.001,\"global\":true}", Map.of(
                        "Retry-After", "0.001",
                        "X-RateLimit-Bucket", "bucket-a",
                        "X-RateLimit-Scope", "global",
                        "X-RateLimit-Global", "true"));
                return;
            }
            respond(exchange, 200, "{\"ok\":true}", Map.of());
        });

        DiscordApiResponse response = client("token").request("GET", "/limited", Map.of(), null, null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.rateLimitBucket()).isEqualTo("bucket-a");
        assertThat(response.rateLimitScope()).isEqualTo("global");
        assertThat(response.globalRateLimit()).isTrue();
        assertThat(response.retryAfter()).isEqualTo(Duration.ofMillis(1));
        assertThat(calls.get()).isEqualTo(2);
        assertThat(sleeps).containsExactly(Duration.ofMillis(1));
    }

    @Test
    void exposesRateLimitMetadataWhenRetriesExhausted() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        startServer(exchange -> {
            calls.incrementAndGet();
            respond(exchange, 429, "{\"message\":\"rate limited\",\"retry_after\":0.002}", Map.of(
                    "Retry-After", "0.002",
                    "X-RateLimit-Bucket", "bucket-b",
                    "X-RateLimit-Scope", "shared"));
        });

        assertThatThrownBy(() -> client("token", URI.create("http://localhost:" + server.getAddress().getPort()), 1)
                .request("GET", "/limited", Map.of(), null, null))
                .isInstanceOf(DiscordApiException.class)
                .hasMessageContaining("rateLimitScope=shared")
                .satisfies(error -> {
                    DiscordApiException exception = (DiscordApiException) error;
                    assertThat(exception.getRateLimitBucket()).isEqualTo("bucket-b");
                    assertThat(exception.getRateLimitScope()).isEqualTo("shared");
                    assertThat(exception.isGlobalRateLimit()).isFalse();
                    assertThat(exception.getRetryAfter()).isEqualTo(Duration.ofMillis(2));
                });
        assertThat(calls.get()).isEqualTo(2);
        assertThat(sleeps).containsExactly(Duration.ofMillis(2));
    }

    @Test
    void parsesDiscordErrorBody() throws Exception {
        startServer(exchange -> respond(exchange, 403, "{\"message\":\"Missing Permissions\",\"code\":50013,\"errors\":{\"field\":\"bad\"}}", Map.of()));

        assertThatThrownBy(() -> client("secret-token").request("PATCH", "/guild", Map.of(), Map.of("name", "x"), null))
                .isInstanceOf(DiscordApiException.class)
                .hasMessageContaining("status 403")
                .hasMessageContaining("50013")
                .hasMessageContaining("Missing Permissions")
                .hasMessageNotContaining("secret-token");
    }

    @Test
    void encodesQueryJsonAndMultipartBodies() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        startServer(exchange -> {
            if (calls.incrementAndGet() == 1) {
                assertThat(exchange.getRequestURI().getRawQuery()).isEqualTo("name=a%20b");
                assertThat(exchange.getRequestHeaders().getFirst("Content-Type")).isEqualTo("application/json");
                assertThat(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("{\"value\":1}");
                respond(exchange, 200, "{}", Map.of());
                return;
            }
            assertThat(exchange.getRequestHeaders().getFirst("Content-Type")).startsWith("multipart/form-data; boundary=");
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            assertThat(body).contains("name=\"payload_json\"");
            assertThat(body).contains("{\"name\":\"test\"}");
            assertThat(body).contains("name=\"file\"; filename=\"file\"");
            assertThat(body).contains("abc");
            respond(exchange, 200, "{}", Map.of());
        });

        DiscordApiClient client = client("token");
        client.request("POST", "/json", Map.of("name", "a b"), Map.of("value", 1), null);
        client.multipart("POST", "/multipart", Map.of(), Map.of("payload_json", "{\"name\":\"test\"}"), Map.of("file", "abc".getBytes(StandardCharsets.UTF_8)), null);
    }

    @Test
    void preservesConfiguredApiBasePath() throws Exception {
        startServer(exchange -> {
            assertThat(exchange.getRequestURI().getRawPath()).isEqualTo("/api/v10/test");
            respond(exchange, 200, "{}", Map.of());
        });

        client("token", URI.create("http://localhost:" + server.getAddress().getPort() + "/api/v10"))
                .request("GET", "/test", Map.of(), null, null);
    }

    private DiscordApiClient client(String token) {
        return client(token, URI.create("http://localhost:" + server.getAddress().getPort()));
    }

    private DiscordApiClient client(String token, URI baseUri) {
        return client(token, baseUri, 2);
    }

    private DiscordApiClient client(String token, URI baseUri, int maxRateLimitRetries) {
        return new DiscordApiClient(java.net.http.HttpClient.newHttpClient(), new ObjectMapper(), token, baseUri, maxRateLimitRetries, sleeps::add);
    }

    private void startServer(ExchangeHandler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            try {
                handler.handle(exchange);
            } catch (AssertionError error) {
                respond(exchange, 500, error.getMessage(), Map.of());
            } catch (Exception error) {
                throw new IOException(error);
            }
        });
        server.start();
    }

    private void respond(HttpExchange exchange, int status, String body, Map<String, String> headers) throws IOException {
        for (Map.Entry<String, String> header : headers.entrySet()) {
            exchange.getResponseHeaders().add(header.getKey(), header.getValue());
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        if (status == 204 || status == 304) {
            exchange.sendResponseHeaders(status, -1);
        } else {
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }

    @FunctionalInterface
    private interface ExchangeHandler {
        void handle(HttpExchange exchange) throws Exception;
    }
}
