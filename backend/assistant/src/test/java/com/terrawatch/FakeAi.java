package com.terrawatch;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Small web servers that behave like Claude's API and like our Python service. Tests stay
 * free and give the same result every time, but use real HTTP.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeAi {

	private static final JsonMapper JSON = new JsonMapper();

	private static final int DIMENSIONS = 384;

	/** What Claude was asked, as JSON. */
	public final List<JsonNode> claudeRequests = new CopyOnWriteArrayList<>();

	private volatile Supplier<Map<String, Object>> claude;

	private volatile int mlStatus;

	FakeAi() {
		reset();
	}

	public void reset() {
		this.claudeRequests.clear();
		claudeStops("refusal", "");
		this.mlStatus = 200;
	}

	public void claudeStops(String reason, String text) {
		this.claude = () -> message(reason, List.of(Map.of("type", "text", "text", text)));
	}

	/** Claude answers and quotes from one of the documents it got. */
	public void claudeCites(String text, String quote, int document) {
		this.claude = () -> message("end_turn", List.of(Map.of("type", "text", "text", text, "citations",
				List.of(Map.of("type", "char_location", "cited_text", quote, "document_index", document,
						"document_title", "", "start_char_index", 0, "end_char_index", quote.length())))));
	}

	public void claudeIsDown() {
		this.claude = () -> null;
	}

	public void mlAnswers(int status) {
		this.mlStatus = status;
	}

	@Bean(destroyMethod = "")
	HttpServer aiServer() throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/v1/messages", this::askClaude);
		server.createContext("/embed", (exchange) -> answerAsMl(exchange, FakeAi::embed));
		server.createContext("/temperature", (exchange) -> answerAsMl(exchange, FakeAi::predict));
		server.start();
		return server;
	}

	@Bean
	DynamicPropertyRegistrar aiProperties(HttpServer aiServer) {
		String url = "http://localhost:" + aiServer.getAddress().getPort();
		return (registry) -> {
			registry.add("spring.ai.anthropic.base-url", () -> url);
			registry.add("terrawatch.ml.url", () -> url);
		};
	}

	private void askClaude(HttpExchange exchange) throws IOException {
		this.claudeRequests.add(JSON.readTree(exchange.getRequestBody()));
		Map<String, Object> answer = this.claude.get();
		send(exchange, (answer != null) ? 200 : 529, (answer != null) ? answer
				: Map.of("type", "error", "error", Map.of("type", "overloaded_error", "message", "Overloaded")));
	}

	private static Map<String, Object> message(String stopReason, List<Map<String, Object>> content) {
		return Map.of("id", "msg_1", "type", "message", "role", "assistant", "model", "claude-test", "content",
				content, "stop_reason", stopReason, "usage", Map.of("input_tokens", 10, "output_tokens", 5));
	}

	private void answerAsMl(HttpExchange exchange, java.util.function.Function<JsonNode, Object> service)
			throws IOException {
		JsonNode request = JSON.readTree(exchange.getRequestBody());
		if (this.mlStatus == 200) {
			send(exchange, 200, service.apply(request));
		}
		else {
			send(exchange, this.mlStatus, Map.of("detail", "Only 3 days of history"));
		}
	}

	/** Texts with the same words get similar vectors. The real model also knows about meaning. */
	private static Object embed(JsonNode request) {
		return Map.of("vectors", request.get("texts").valueStream().map((text) -> {
			float[] vector = new float[DIMENSIONS];
			vector[0] = 0.01f; // a vector of only zeros has no direction
			Arrays.stream(text.asString().toLowerCase(Locale.ROOT).split("\\W+"))
				.filter((word) -> word.length() > 3)
				.forEach((word) -> vector[Math.floorMod(word.hashCode(), DIMENSIONS)]++);
			return vector;
		}).toList());
	}

	/** Always 30 °C, between 28 and 33. */
	private static Object predict(JsonNode request) {
		Instant first = Instant.parse(request.get("start").asString())
			.plusSeconds(3600L * request.get("values").size());
		return Map.of("hours", IntStream.range(0, 24)
			.mapToObj((i) -> Map.of("time", first.plusSeconds(3600L * i).toString(), "temperature", 30, "low", 28,
					"high", 33, "yesterday", 26))
			.toList(), "score",
				Map.of("days", 365, "model", 0.9, "yesterday", 1.1, "usual", 1.5, "inside_range", 0.8));
	}

	private static void send(HttpExchange exchange, int status, Object body) throws IOException {
		byte[] json = JSON.writeValueAsBytes(body);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, json.length);
		exchange.getResponseBody().write(json);
		exchange.close();
	}

}
