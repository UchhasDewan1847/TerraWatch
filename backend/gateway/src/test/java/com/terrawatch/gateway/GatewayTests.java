package com.terrawatch.gateway;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;

/** Uses small web servers in place of the services. Redis is missing on purpose. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "management.server.port=0")
@AutoConfigureWebTestClient
class GatewayTests {

	private static final Map<String, HttpServer> SERVICES = Map.of("core", start("core"), "notification",
			start("notification"));

	private static final List<Headers> REQUESTS = new CopyOnWriteArrayList<>();

	@LocalServerPort
	int port;

	@Autowired
	WebTestClient client;

	@DynamicPropertySource
	static void addresses(DynamicPropertyRegistry registry) {
		SERVICES.forEach((name, server) -> registry.add(name.toUpperCase() + "_URL",
				() -> "http://localhost:" + server.getAddress().getPort()));
		registry.add("ASSISTANT_URL", () -> "http://localhost:1"); // nobody listens there
		registry.add("REDIS_HOST", () -> "localhost");
		registry.add("spring.data.redis.port", () -> 1);
	}

	@BeforeEach
	void forget() {
		REQUESTS.clear();
	}

	@AfterAll
	static void stop() {
		SERVICES.values().forEach((server) -> server.stop(0));
	}

	@ParameterizedTest
	@CsvSource({ "/api/v1/alerts, core", "/api/v1/alerts/5/events, core", "/api/v1/sites/5/risk, core",
			"/api/v1/alerts/5/messages, notification", "/api/v1/admin/failed-emails, notification",
			"/api/v1/admin/failed-emails/replay, notification", "/api/v1/admin/jobs, core" })
	void sendsRequestsToTheRightService(String path, String service) {
		this.client.get().uri(path).exchange().expectStatus().isOk().expectBody(String.class).isEqualTo(service);
	}

	@ParameterizedTest
	@CsvSource({ "/api/v1/questions", "/api/v1/alerts/5/message", "/api/v1/sites/5/prediction" })
	void explainsThatOnlyTheAssistantIsDown(String path) {
		this.client.get()
			.uri(path)
			.exchange()
			.expectStatus()
			.isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
			.expectBody()
			.jsonPath("$.detail")
			.value((detail) -> assertThat(detail.toString()).contains("assistant", "still work"));
		this.client.get().uri("/api/v1/alerts").exchange().expectStatus().isOk();
	}

	@ParameterizedTest
	@CsvSource({ "/internal/keys", "/internal/system/sites", "/api/../internal/system/sites",
			"/api/%2e%2e/internal/system/sites",
			"/api/..%2finternal/system/sites", "/api/%252e%252e/internal/system/sites",
			"/api/..;/internal/system/sites", "/actuator/env", "/actuator/prometheus" })
	void internalAddressesDoNotExistOutside(String path) {
		URI address = URI.create("http://localhost:" + this.port + path);
		this.client.get().uri(address).exchange().expectStatus().is4xxClientError();
		assertThat(REQUESTS).isEmpty();
	}

	@Test
	void visitorsCannotPretendToBeAServiceOrAnotherAddress() {
		this.client.get()
			.uri("/api/v1/sites")
			.header("X-Internal-Key", "only-for-local-development")
			.header("X-Forwarded-For", "1.2.3.4")
			.exchange()
			.expectStatus()
			.isOk();
		assertThat(REQUESTS.getFirst()).doesNotContainKey("X-internal-key");
		assertThat(REQUESTS.getFirst().get("X-forwarded-for")).containsExactly("127.0.0.1");
	}

	private static HttpServer start(String name) {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.createContext("/", (exchange) -> {
				REQUESTS.add(exchange.getRequestHeaders());
				exchange.sendResponseHeaders(200, name.length());
				exchange.getResponseBody().write(name.getBytes());
				exchange.close();
			});
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
