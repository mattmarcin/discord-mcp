package dev.saseq.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.DiscordApiResponse;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

class RecordingDiscordApiClient extends DiscordApiClient {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    final List<RecordedRequest> records = new ArrayList<>();
    private final ArrayDeque<DiscordApiResponse> responses = new ArrayDeque<>();

    RecordingDiscordApiClient(String... responseBodies) {
        super(java.net.http.HttpClient.newHttpClient(), MAPPER, "token", URI.create("http://localhost/api/v10"), 0, (Duration ignored) -> {
        });
        for (String responseBody : responseBodies) {
            responses.add(response(responseBody));
        }
    }

    @Override
    public DiscordApiResponse request(String method, String path, Map<String, String> query, Object body, String auditLogReason) {
        records.add(new RecordedRequest(method, path, query, body, auditLogReason, Map.of(), Map.of(), false));
        return nextResponse();
    }

    @Override
    public DiscordApiResponse multipart(String method,
                                        String path,
                                        Map<String, String> query,
                                        Map<String, String> fields,
                                        Map<String, byte[]> files,
                                        String auditLogReason) {
        records.add(new RecordedRequest(method, path, query, null, auditLogReason, fields, files, true));
        return nextResponse();
    }

    RecordedRequest last() {
        return records.get(records.size() - 1);
    }

    private DiscordApiResponse nextResponse() {
        if (responses.isEmpty()) {
            return response("{}");
        }
        return responses.removeFirst();
    }

    private DiscordApiResponse response(String body) {
        try {
            JsonNode json = body == null || body.isBlank() ? null : MAPPER.readTree(body);
            return new DiscordApiResponse(200, body, json, Map.of(), null, null, false, null);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid fake response JSON", e);
        }
    }

    record RecordedRequest(String method,
                           String path,
                           Map<String, String> query,
                           Object body,
                           String auditLogReason,
                           Map<String, String> fields,
                           Map<String, byte[]> files,
                           boolean multipart) {
    }
}
