package com.terrawatch.live;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.terrawatch.IntegrationTest;
import com.terrawatch.messages.LiveUpdates;
import com.terrawatch.security.Role;
import com.terrawatch.testing.FakeCore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/** Who may connect, who hears what, and what happens to connections over time. */
@IntegrationTest
class LiveConnectionTests {

	private static final String EARTHQUAKES = "/topic/earthquakes";

	private static final String ALERTS = "/topic/companies/1/alerts";

	@LocalServerPort
	int port;

	@Autowired
	LiveUpdates updates;

	@Autowired
	FakeCore core;

	String manager;

	@BeforeEach
	void setUp() {
		this.core.reset();
		this.manager = this.core.signIn(1, 1, Role.SAFETY_MANAGER, "Manager");
	}

	@Test
	void theWholeCompanyHearsAboutItsAlerts() throws Exception {
		try (LiveClient browser = connect(this.manager).follow(ALERTS)) {
			this.updates.send(ALERTS, Map.of("changed", true));
			awaitMessages(browser, 1);

			assertThat(browser.messages()).containsExactly("{\"changed\":true}");
		}
	}

	@Test
	void privateTopicsAreClosedToOthers() throws Exception {
		try (LiveClient visitor = connect(null); LiveClient stranger = connect(this.core.signIn(2, 2, Role.COMPANY_ADMIN, "Eve"))) {
			for (LiveClient client : List.of(visitor, stranger)) {
				client.tryToFollow(ALERTS);
				client.tryToFollow("/topic/**");
				client.tryToFollow("/topic/companies/*/alerts");
				client.follow(EARTHQUAKES);
			}
			this.updates.send(ALERTS, Map.of("changed", true));
			this.updates.send(EARTHQUAKES, Map.of("last", true));
			awaitMessages(visitor, 1);
			awaitMessages(stranger, 1);

			assertThat(visitor.messages()).containsExactly("{\"last\":true}");
			assertThat(stranger.messages()).containsExactly("{\"last\":true}");
		}
	}

	@Test
	void browsersCannotPublishNewsThemselves() throws Exception {
		try (LiveClient browser = connect(this.manager).follow(EARTHQUAKES)) {
			browser.send(EARTHQUAKES, "{\"fake\":true}");
			this.updates.send(EARTHQUAKES, Map.of("last", true));
			awaitMessages(browser, 1);

			assertThat(browser.messages()).containsExactly("{\"last\":true}");
		}
	}

	@Test
	void falseTokensAreRefused() {
		assertThatThrownBy(() -> connect("nonsense")).isInstanceOf(Exception.class);
	}

	@Test
	void connectionEndsWithItsToken() throws Exception {
		String token = this.core.signIn(1, 1, Role.SUPERVISOR, "Short", Instant.now().plusSeconds(2));

		try (LiveClient browser = connect(token)) {
			assertThat(browser.isConnected()).isTrue();
			await().atMost(Duration.ofSeconds(6)).until(() -> !browser.isConnected());
		}
	}

	@Test
	void otherWebsitesCannotConnect() {
		WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
		headers.setOrigin("https://evil.example");

		assertThatThrownBy(() -> new StandardWebSocketClient()
			.execute(new TextWebSocketHandler(), headers, URI.create("ws://localhost:" + this.port + "/ws"))
			.get(5, TimeUnit.SECONDS)).hasStackTraceContaining("403");
	}

	private LiveClient connect(String token) throws Exception {
		return new LiveClient(this.port, token, this.updates);
	}

	private static void awaitMessages(LiveClient client, int count) {
		await().atMost(Duration.ofSeconds(5)).until(() -> client.messages().size() >= count);
	}

}
