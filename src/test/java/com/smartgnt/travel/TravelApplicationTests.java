package com.smartgnt.travel;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.address=127.0.0.1")
class TravelApplicationTests {

    private static final String TRIP = "?destination=Brest&days=1&budget=120";
    private static final ChatCompletionStub PROVIDERS = new ChatCompletionStub();
    private static final JsonMapper JSON = new JsonMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();

    @Value("${local.server.port}")
    private int port;

    @DynamicPropertySource
    static void useLocalProviders(DynamicPropertyRegistry properties) {
        properties.add("spring.ai.openai.base-url", PROVIDERS::url);
        properties.add("spring.ai.openai.chat.base-url", PROVIDERS::url);
        properties.add("spring.ai.openai.api-key", () -> "test-openai");
        properties.add("spring.ai.openai.chat.api-key", () -> "test-openai");
        properties.add("groq.base-url", () -> PROVIDERS.url() + "/openai");
        properties.add("groq.api-key", () -> "test-groq");
    }

    @AfterAll
    static void stopProviders() {
        PROVIDERS.close();
        HTTP.close();
    }

    @Test
    void contextLoads() {
    }

    @ParameterizedTest
    @CsvSource({"'',groq", "&model=groq,groq", "&model=openai,openai"})
    void recommendSelectsProvider(String selection, String provider) throws Exception {
        assertEquals(provider, ok("recommend" + TRIP + selection).body());
    }

    @ParameterizedTest
    @CsvSource({"'',groq", "&model=groq,groq", "&model=openai,openai"})
    void itineraryReturnsStructuredDays(String selection, String provider) throws Exception {
        var result = JSON.readTree(ok("itinerary" + TRIP + selection).body());
        assertEquals("Brest", result.path("destination").asString());
        assertEquals(1, result.path("numberOfDays").asInt());
        assertEquals(provider, result.at("/days/0/timeslots/0/description").asString());
    }

    @ParameterizedTest
    @CsvSource({"'',groq", "&model=groq,groq", "&model=openai,openai"})
    void streamReturnsServerSentEvents(String selection, String provider) throws Exception {
        var response = ok("stream" + TRIP + selection);
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/event-stream"));
        var chunks = response.body().lines().filter(line -> line.startsWith("data:"))
                .map(line -> line.substring(5).strip()).toList();
        assertEquals(provider + "-Brest", String.join("", chunks));
    }

    @Test
    void chatKeepsMemoryWithinOneConversation() throws Exception {
        assertEquals("saved", ok("chat?input=Remember%20Brest&conversationId=first").body());
        assertEquals("Brest", ok("chat?input=Which%20city&conversationId=first").body());
        assertEquals("unknown", ok("chat?input=Which%20city&conversationId=second").body());
    }

    @Test
    void compareReturnsEachProvidersAnswer() throws Exception {
        var comparison = JSON.readTree(ok("compare?input=Hello").body());
        assertEquals("groq", comparison.path("groq").asString());
        assertEquals("openai", comparison.path("openai").asString());
    }

    @Test
    void invalidTripIsRejected() throws Exception {
        assertEquals(400, get("recommend?destination=Brest&days=0&budget=120").statusCode());
    }

    private HttpResponse<String> ok(String path) throws Exception {
        var response = get(path);
        assertEquals(200, response.statusCode(), response::body);
        return response;
    }

    private HttpResponse<String> get(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/travel/" + path))
                .header("Accept", path.startsWith("stream?") ? "text/event-stream" : "*/*")
                .timeout(Duration.ofSeconds(15)).GET().build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
