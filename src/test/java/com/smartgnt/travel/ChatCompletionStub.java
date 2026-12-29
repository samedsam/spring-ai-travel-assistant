package com.smartgnt.travel;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** Deterministic HTTP responses for the two OpenAI-compatible chat endpoints. */
final class ChatCompletionStub implements AutoCloseable {
    private final JsonMapper json = new JsonMapper();
    private final HttpServer server;

    ChatCompletionStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/chat/completions", exchange -> respond(exchange, "openai"));
            server.createContext("/openai/v1/chat/completions", exchange -> respond(exchange, "groq"));
            server.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void respond(HttpExchange exchange, String provider) throws IOException {
        try (exchange) {
            if (!("Bearer test-" + provider).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.sendResponseHeaders(401, -1);
                return;
            }
            JsonNode request = json.readTree(exchange.getRequestBody());
            String model = request.path("model").asString();
            boolean stream = request.path("stream").asBoolean(false);
            String response = stream
                    ? chunk(model, provider, false) + chunk(model, "-Brest", true) + "data: [DONE]\n\n"
                    : completion(model, answer(request.path("messages"), provider));
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", stream ? "text/event-stream" : "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    private String answer(JsonNode messages, String provider) {
        String last = messages.get(messages.size() - 1).path("content").asString();
        if (last.contains("itinerary")) {
            return """
                    {"destination":"Brest","numberOfDays":1,"days":[{"day":1,"timeslots":[
                      {"time":"10:00","activity":"Harbour walk","description":"%s"}]}]}
                    """.formatted(provider);
        }
        if (last.equals("Remember Brest")) {
            return "saved";
        }
        if (last.equals("Which city")) {
            return messages.toString().contains("Remember Brest") ? "Brest" : "unknown";
        }
        return provider;
    }

    private String completion(String model, String content) {
        var message = Map.of("role", "assistant", "content", content);
        var choice = Map.of("index", 0, "message", message, "finish_reason", "stop");
        return json.writeValueAsString(Map.of("id", "test", "object", "chat.completion",
                "model", model, "created", 1700000000, "choices", List.of(choice)));
    }

    private String chunk(String model, String content, boolean last) {
        var delta = Map.of("role", "assistant", "content", content);
        var choice = json.createObjectNode().put("index", 0);
        choice.set("delta", json.valueToTree(delta));
        if (last) {
            choice.put("finish_reason", "stop");
        }
        return "data: " + json.writeValueAsString(Map.of("id", "test", "object", "chat.completion.chunk",
                "model", model, "created", 1700000000, "choices", List.of(choice))) + "\n\n";
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
