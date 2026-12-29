package com.terrawatch.gateway;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;

/** The test itself plays the web server in front of the gateway. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = { "management.server.port=0", "terrawatch.trusted-proxy=127.0.0.0/8" })
@AutoConfigureWebTestClient
class VisitorAddressTests {

	private static HttpServer core;

	private static volatile List<String> received;

	@Autowired
	WebTestClient client;

	@BeforeAll
	static void start() throws IOException {
		core = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		core.createContext("/", (exchange) -> {
			received = exchange.getRequestHeaders().get("X-Forwarded-For");
			exchange.sendResponseHeaders(200, -1);
			exchange.close();
		});
		core.start();
	}

	@AfterAll
	static void stop() {
		core.stop(0);
	}

	@DynamicPropertySource
	static void addresses(DynamicPropertyRegistry registry) {
		registry.add("CORE_URL", () -> "http://localhost:" + core.getAddress().getPort());
		registry.add("spring.data.redis.port", () -> 1);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			203.0.113.7                 | 203.0.113.7
			1.2.3.4, 203.0.113.7        | 203.0.113.7
			2001:db8::1                 | 2001:db8:0:0:0:0:0:1
			nonsense                    | 127.0.0.1
			""")
	void onlyTheEntryOfOurWebServerCounts(String header, String expected) {
		this.client.get().uri("/api/v1/sites").header("X-Forwarded-For", header).exchange().expectStatus().isOk();
		assertThat(received).containsExactly(expected);
	}

}
