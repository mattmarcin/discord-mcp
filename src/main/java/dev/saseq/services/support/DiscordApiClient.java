package dev.saseq.services.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

public class DiscordApiClient {
    public static final String DEFAULT_BASE_URL = "https://discord.com/api/v10";

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String token;
    private final URI baseUri;
    private final int maxRateLimitRetries;
    private final Sleeper sleeper;

    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    public DiscordApiClient(String token, ObjectMapper objectMapper) {
        this(HttpClient.newHttpClient(), objectMapper, token, URI.create(DEFAULT_BASE_URL), 2, duration -> Thread.sleep(duration.toMillis()));
    }

    public DiscordApiClient(HttpClient httpClient, ObjectMapper objectMapper, String token, URI baseUri, int maxRateLimitRetries, Sleeper sleeper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.token = token == null ? "" : token;
        this.baseUri = baseUri;
        this.maxRateLimitRetries = Math.max(0, maxRateLimitRetries);
        this.sleeper = sleeper;
    }

    public DiscordApiResponse request(String method, String path, Map<String, String> query, Object body, String auditLogReason) {
        return send(new DiscordApiRequest(method, path, query, body, auditLogReason), false, null, null);
    }

    public DiscordApiResponse multipart(String method,
                                        String path,
                                        Map<String, String> query,
                                        Map<String, String> fields,
                                        Map<String, byte[]> files,
                                        String auditLogReason) {
        return send(new DiscordApiRequest(method, path, query, null, auditLogReason), true, fields, files);
    }

    private DiscordApiResponse send(DiscordApiRequest request,
                                    boolean multipart,
                                    Map<String, String> fields,
                                    Map<String, byte[]> files) {
        int attempts = 0;
        DiscordApiResponse lastRateLimitResponse = null;
        while (true) {
            try {
                HttpResponse<String> response = httpClient.send(buildHttpRequest(request, multipart, fields, files), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                DiscordApiResponse apiResponse = parseResponse(response);
                if (apiResponse.statusCode() == 429 && attempts < maxRateLimitRetries) {
                    lastRateLimitResponse = apiResponse;
                    attempts++;
                    Duration delay = apiResponse.retryAfter() == null ? Duration.ZERO : apiResponse.retryAfter();
                    sleeper.sleep(delay);
                    continue;
                }
                apiResponse = apiResponse.withRateLimitMetadataFrom(lastRateLimitResponse);
                if (!apiResponse.isSuccess()) {
                    throw toException(apiResponse);
                }
                return apiResponse;
            } catch (DiscordApiException e) {
                throw e;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while calling Discord API", e);
            } catch (IOException e) {
                throw new IllegalStateException("Failed to call Discord API: " + redact(e.getMessage()), e);
            }
        }
    }

    private HttpRequest buildHttpRequest(DiscordApiRequest request,
                                         boolean multipart,
                                         Map<String, String> fields,
                                         Map<String, byte[]> files) throws IOException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(buildUri(request.path(), request.query()))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bot " + token)
                .header("User-Agent", "discord-mcp (https://github.com/SaseQ/discord-mcp, 1.0.0)");

        if (request.auditLogReason() != null && !request.auditLogReason().isBlank()) {
            builder.header("X-Audit-Log-Reason", encode(request.auditLogReason()));
        }

        if (multipart) {
            MultipartBody multipartBody = buildMultipartBody(fields, files);
            builder.header("Content-Type", "multipart/form-data; boundary=" + multipartBody.boundary());
            builder.method(request.method(), HttpRequest.BodyPublishers.ofByteArray(multipartBody.body()));
        } else if (request.body() != null) {
            builder.header("Content-Type", "application/json");
            builder.method(request.method(), HttpRequest.BodyPublishers.ofString(toJson(request.body()), StandardCharsets.UTF_8));
        } else {
            builder.method(request.method(), HttpRequest.BodyPublishers.noBody());
        }
        return builder.build();
    }

    private URI buildUri(String path, Map<String, String> query) {
        String normalizedPath = path.startsWith("/") ? path.substring(1) : path;
        String base = baseUri.toString();
        String separator = base.endsWith("/") ? "" : "/";
        String queryString = query == null || query.isEmpty()
                ? ""
                : query.entrySet().stream()
                .filter(entry -> entry.getValue() != null)
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
        return URI.create(base + separator + normalizedPath + (queryString.isEmpty() ? "" : "?" + queryString));
    }

    private DiscordApiResponse parseResponse(HttpResponse<String> response) {
        String rawBody = response.body() == null ? "" : response.body();
        String body = redact(rawBody);
        JsonNode jsonBody = parseJsonOrNull(body);
        Map<String, List<String>> headers = new LinkedHashMap<>(response.headers().map());
        String retryAfterHeader = firstHeader(headers, "retry-after").orElse(null);
        Duration retryAfter = parseRetryAfter(retryAfterHeader, jsonBody);
        return new DiscordApiResponse(
                response.statusCode(),
                body,
                jsonBody,
                headers,
                firstHeader(headers, "x-ratelimit-bucket").orElse(null),
                firstHeader(headers, "x-ratelimit-scope").orElse(null),
                firstHeader(headers, "x-ratelimit-global").map(Boolean::parseBoolean).orElse(false) || jsonBoolean(jsonBody, "global"),
                retryAfter);
    }

    private DiscordApiException toException(DiscordApiResponse response) {
        JsonNode json = response.jsonBody();
        Integer code = json != null && json.has("code") && json.get("code").canConvertToInt() ? json.get("code").asInt() : null;
        String message = json != null && json.has("message") ? json.get("message").asText() : null;
        JsonNode errors = json != null ? json.get("errors") : null;
        return new DiscordApiException(
                response.statusCode(),
                code,
                message,
                errors,
                response.body(),
                response.rateLimitBucket(),
                response.rateLimitScope(),
                response.globalRateLimit(),
                response.retryAfter());
    }

    private String toJson(Object body) throws IOException {
        if (body instanceof String stringBody) {
            return stringBody;
        }
        return objectMapper.writeValueAsString(body);
    }

    private JsonNode parseJsonOrNull(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(body);
        } catch (IOException e) {
            return null;
        }
    }

    private Duration parseRetryAfter(String retryAfterHeader, JsonNode jsonBody) {
        if (retryAfterHeader != null && !retryAfterHeader.isBlank()) {
            return secondsToDuration(retryAfterHeader);
        }
        if (jsonBody != null && jsonBody.has("retry_after")) {
            return secondsToDuration(jsonBody.get("retry_after").asText());
        }
        return null;
    }

    private Duration secondsToDuration(String value) {
        try {
            double seconds = Double.parseDouble(value);
            return Duration.ofMillis(Math.max(0L, Math.round(seconds * 1000.0)));
        } catch (NumberFormatException e) {
            return Duration.ZERO;
        }
    }

    private Optional<String> firstHeader(Map<String, List<String>> headers, String name) {
        return headers.entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase(name))
                .flatMap(entry -> entry.getValue().stream())
                .findFirst();
    }

    private boolean jsonBoolean(JsonNode json, String field) {
        return json != null && json.has(field) && json.get(field).asBoolean(false);
    }

    private MultipartBody buildMultipartBody(Map<String, String> fields, Map<String, byte[]> files) throws IOException {
        String boundary = "discord-mcp-" + UUID.randomUUID();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (fields != null) {
            for (Map.Entry<String, String> field : fields.entrySet()) {
                if (field.getValue() == null) {
                    continue;
                }
                writeAscii(output, "--" + boundary + "\r\n");
                writeAscii(output, "Content-Disposition: form-data; name=\"" + escapeMultipart(field.getKey()) + "\"\r\n\r\n");
                output.write(field.getValue().getBytes(StandardCharsets.UTF_8));
                writeAscii(output, "\r\n");
            }
        }
        if (files != null) {
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                if (file.getValue() == null) {
                    continue;
                }
                writeAscii(output, "--" + boundary + "\r\n");
                writeAscii(output, "Content-Disposition: form-data; name=\"" + escapeMultipart(file.getKey()) + "\"; filename=\"" + escapeMultipart(file.getKey()) + "\"\r\n");
                writeAscii(output, "Content-Type: application/octet-stream\r\n\r\n");
                output.write(file.getValue());
                writeAscii(output, "\r\n");
            }
        }
        writeAscii(output, "--" + boundary + "--\r\n");
        return new MultipartBody(boundary, output.toByteArray());
    }

    private void writeAscii(ByteArrayOutputStream output, String value) throws IOException {
        output.write(value.getBytes(StandardCharsets.US_ASCII));
    }

    private String escapeMultipart(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String redact(String value) {
        if (value == null || value.isEmpty() || token.isBlank()) {
            return value;
        }
        return value.replace(token, "[redacted]");
    }

    private record MultipartBody(String boundary, byte[] body) {
    }
}
