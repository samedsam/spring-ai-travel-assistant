# Travel Assistant with Spring AI

Build a travel API that streams a story, returns a structured itinerary, remembers
a conversation and compares two chat models. Follow the
[SmartGNT ChatClient tutorial](https://smartgnt.com/blog/spring-ai-chatclient-tutorial/)
for the implementation.

## Run the tests first

Use a JDK, either **21** or **25**. This branch targets Java 21 bytecode on
both JDKs. The wrapper downloads Maven 3.9.14 and the build dependencies on
first use. The tests run the Spring Boot application on a random loopback port.
A local HTTP server simulates the providers, so no API keys are needed for tests.

```sh
sh mvnw --version
sh mvnw clean verify
```

On Windows, use `mvnw.cmd` in place of `sh mvnw`. Check the JDK in the
Maven version output if it differs from the one selected in your IDE.

## Start the application

Set `GROQ_API_KEY` and `OPENAI_API_KEY` in your local environment before
starting. Keep them out of source control. The running application uses real
providers. Requests may incur charges.

```sh
sh mvnw spring-boot:run
```

## Try the five GET endpoints

```sh
base='http://localhost:8080/api/travel'
trip='destination=Brest&days=1&budget=120'

curl "$base/recommend?$trip"
curl "$base/itinerary?$trip&model=openai"
curl -N -H 'Accept: text/event-stream' "$base/stream?$trip"
curl -G "$base/chat" --data-urlencode 'input=Remember Brest' --data-urlencode 'conversationId=demo-1'
curl -G "$base/chat" --data-urlencode 'input=Which city?' --data-urlencode 'conversationId=demo-1'
curl -G "$base/compare" --data-urlencode 'input=What can I visit in Brest?'
```

The first three endpoints use Groq by default. Pass `model=openai` to use
OpenAI. Use at least one day and a non-negative budget in euros.
The chat route uses Groq. Repeat the second chat request with `demo-2` to
try a fresh conversation. Compare sends the same question to both providers.

This demo uses in-memory history. A conversation ID is not an access control.
Use synthetic prompts because GET query strings can appear in logs.

The configured model IDs are `llama-3.3-70b-versatile` for Groq and `gpt-4o`
for OpenAI. Check provider availability before running live requests.

Built by [SmartGNT](https://smartgnt.com/) with Spring Boot 4.0.5 and Spring AI 2.0.0-M4.
