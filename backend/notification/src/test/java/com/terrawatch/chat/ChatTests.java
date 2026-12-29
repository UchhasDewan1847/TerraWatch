package com.terrawatch.chat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.terrawatch.IntegrationTest;
import com.terrawatch.live.LiveClient;
import com.terrawatch.messages.HeatLevel;
import com.terrawatch.messages.LiveUpdates;
import com.terrawatch.security.Role;
import com.terrawatch.testing.FakeCore;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ChatTests {

	private static final long ALERT = 5;

	@LocalServerPort
	int port;

	@Autowired
	MockMvc mvc;

	@Autowired
	LiveUpdates updates;

	@Autowired
	MongoTemplate mongo;

	@Autowired
	StringRedisTemplate redis;

	@Autowired
	FakeCore core;

	@Autowired
	CircuitBreakerRegistry breakers;

	String supervisor;

	String manager;

	@BeforeEach
	void openAnAlert() {
		// Emptied and not dropped, because the service creates its indexes only once
		this.mongo.remove(new Query(), "chat_message");
		this.redis.delete(List.of("terrawatch:limit:chat:1", "terrawatch:limit:chat:2"));
		this.core.reset();
		this.supervisor = this.core.signIn(1, 1, Role.SUPERVISOR, "Supervisor");
		this.manager = this.core.signIn(2, 1, Role.SAFETY_MANAGER, "Manager");
		alert(true);
	}

	private void alert(boolean active) {
		this.core.alert(ALERT, 1, HeatLevel.DANGER, Instant.now(), Instant.now().plusSeconds(3600), active,
				this.supervisor, this.manager);
	}

	@Test
	void messagesAreStoredInOrder() throws Exception {
		post(this.supervisor, "  Moved the team inside ").andExpect(status().isCreated())
			.andExpect(jsonPath("$.text").value("Moved the team inside"))
			.andExpect(jsonPath("$.userName").value("Supervisor"));
		post(this.manager, "Good. Water?").andExpect(status().isCreated());

		messages(this.manager, "").andExpect(jsonPath("$[*].text", contains("Moved the team inside", "Good. Water?")));
	}

	@Test
	void messagesArriveLiveAtOthers() throws Exception {
		try (LiveClient browser = connect(this.manager).follow(topic())) {
			post(this.supervisor, "Hello").andExpect(status().isCreated());
			await().atMost(Duration.ofSeconds(5)).until(() -> browser.messages().size() == 1);

			assertThat(browser.messages().getFirst()).contains("\"text\":\"Hello\"", "\"userName\":\"Supervisor\"");
		}
	}

	@Test
	void othersSeeWhoIsTyping() throws Exception {
		try (LiveClient browser = connect(this.manager).follow(topic());
				LiveClient writer = connect(this.supervisor)) {
			writer.send("/app/alerts/" + ALERT + "/typing", "");
			await().atMost(Duration.ofSeconds(5)).until(() -> browser.messages().size() == 1);

			assertThat(browser.messages().getFirst()).contains("\"typing\":{", "\"userName\":\"Supervisor\"");
		}
	}

	@Test
	void sendingTheSameMessageAgainStoresItOnce() throws Exception {
		UUID clientId = UUID.randomUUID();
		String first = read(post(this.supervisor, clientId, "Hello"), "$.id");
		String second = read(post(this.supervisor, clientId, "Hello"), "$.id");

		assertThat(second).isEqualTo(first);
		messages(this.supervisor, "").andExpect(jsonPath("$", hasSize(1)));
	}

	@Test
	void olderMessagesComeInPages() throws Exception {
		for (int i = 1; i <= 52; i++) {
			// Two people, because one may send only 30 messages a minute
			post((i % 2 == 0) ? this.supervisor : this.manager, "m" + i).andExpect(status().isCreated());
		}
		ResultActions newest = messages(this.manager, "").andExpect(jsonPath("$", hasSize(50)))
			.andExpect(jsonPath("$[49].text").value("m52"));

		messages(this.manager, "?before=" + read(newest, "$[0].id"))
			.andExpect(jsonPath("$[*].text", contains("m1", "m2")));
	}

	@Test
	void floodingTheChatIsStopped() throws Exception {
		for (int i = 0; i < 30; i++) {
			post(this.supervisor, "spam").andExpect(status().isCreated());
		}
		post(this.supervisor, "spam").andExpect(status().isTooManyRequests());
		post(this.manager, "Please stop").andExpect(status().isCreated());
	}

	@Test
	void outsidersCannotReadWriteOrListen() throws Exception {
		String stranger = this.core.signIn(3, 2, Role.COMPANY_ADMIN, "Eve");
		String otherSite = this.core.signIn(4, 1, Role.SUPERVISOR, "B");

		for (String outsider : List.of(stranger, otherSite)) {
			messages(outsider, "").andExpect(status().isNotFound());
			post(outsider, "Hi").andExpect(status().isNotFound());
			try (LiveClient browser = connect(outsider); LiveClient member = connect(this.manager).follow(topic())) {
				browser.tryToFollow(topic());
				browser.send("/app/alerts/" + ALERT + "/typing", "");
				browser.follow("/topic/earthquakes");
				post(this.manager, "Secret").andExpect(status().isCreated());
				await().atMost(Duration.ofSeconds(5)).until(() -> !member.messages().isEmpty());

				assertThat(member.messages()).noneMatch((message) -> message.contains("\"typing\":{"));
				assertThat(browser.messages()).isEmpty();
			}
		}
	}

	@Test
	void closedAlertsKeepTheirChatButTakeNoNewMessages() throws Exception {
		post(this.supervisor, "All inside");
		alert(false);

		post(this.supervisor, "Too late").andExpect(status().isConflict());
		messages(this.supervisor, "").andExpect(jsonPath("$", hasSize(1)));
	}

	@Test
	void nobodyGetsInWhileCoreCannotBeAsked() throws Exception {
		this.core.breakDown();

		messages(this.manager, "").andExpect(status().isServiceUnavailable());
		post(this.manager, "Hi").andExpect(status().isServiceUnavailable());
		for (int i = 0; i < 8; i++) {
			messages(this.manager, "");
		}
		int before = this.core.requests.size();
		messages(this.manager, "").andExpect(status().isServiceUnavailable());
		assertThat(this.core.requests).hasSize(before); // the circuit breaker is open
		this.breakers.circuitBreaker("core").reset();
	}

	@Test
	void anUnknownKeyIsNotTheFaultOfTheVisitor() throws Exception {
		this.core.changeKey(); // core has started again
		String token = this.core.signIn(1, 1, Role.SUPERVISOR, "Supervisor");
		this.core.alert(ALERT, 1, HeatLevel.DANGER, Instant.now(), Instant.now().plusSeconds(3600), true, token);
		this.core.breakKeys();
		messages(token, "").andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.detail").isNotEmpty());

		this.core.reset();
		this.core.alert(ALERT, 1, HeatLevel.DANGER, Instant.now(), Instant.now().plusSeconds(3600), true, token);
		messages(token, "").andExpect(status().isOk()); // the new key was fetched by itself
	}

	@Test
	void invalidMessagesAreRefused() throws Exception {
		post(this.supervisor, "   ").andExpect(status().isBadRequest());
		post(this.supervisor, "x".repeat(1001)).andExpect(status().isBadRequest());
		messages(this.supervisor, "?before=nonsense").andExpect(status().isBadRequest());
	}

	private ResultActions post(String token, String text) throws Exception {
		return post(token, UUID.randomUUID(), text);
	}

	private ResultActions post(String token, UUID clientId, String text) throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.post("/api/v1/alerts/" + ALERT + "/messages")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"clientId\":\"%s\",\"text\":\"%s\"}".formatted(clientId, text)));
	}

	private ResultActions messages(String token, String query) throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.get("/api/v1/alerts/" + ALERT + "/messages" + query)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private static String read(ResultActions result, String path) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
	}

	private String topic() {
		return "/topic/alerts/" + ALERT + "/chat";
	}

	private LiveClient connect(String token) throws Exception {
		return new LiveClient(this.port, token, this.updates);
	}

}
