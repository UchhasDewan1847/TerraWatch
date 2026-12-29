package com.terrawatch.assistant;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import com.terrawatch.FakeAi;
import com.terrawatch.IntegrationTest;
import com.terrawatch.messages.AlertFacts;
import com.terrawatch.messages.EventSender;
import com.terrawatch.messages.Events;
import com.terrawatch.messages.HeatLevel;
import com.terrawatch.security.Role;
import com.terrawatch.testing.FakeCore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AlertMessageTests {

	private static final JsonMapper JSON = new JsonMapper();

	private final Instant start = Instant.now().truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS);

	@Autowired
	MockMvc mvc;

	@Autowired
	EventSender events;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	FakeAi ai;

	@Autowired
	FakeCore core;

	String supervisor;

	@BeforeEach
	void setUp() {
		this.core.reset();
		this.ai.reset();
		this.supervisor = this.core.signIn(1, 1, Role.SUPERVISOR, "Rahim");
	}

	@AfterEach
	void cleanUp() {
		this.jdbc.sql("delete from alert_message").update();
		this.ai.reset();
	}

	@Test
	void usesTheTextFromClaudeUntilTheAlertChanges() throws Exception {
		AlertFacts alert = alert(HeatLevel.DANGER, 4);
		AlertMessage fixed = message();
		assertThat(fixed).isEqualTo(FixedMessage.of(alert));

		this.ai.claudeStops("end_turn", texts(fixed.english() + " Stay safe.", fixed.bangla()));
		this.events.send(Events.ALERT_CHANGED, List.of(alert));
		await().atMost(Duration.ofSeconds(10)).until(() -> message().writtenByAi());
		assertThat(message().english()).endsWith("Stay safe.");

		alert(HeatLevel.EXTREME_DANGER, 4);
		assertThat(message().writtenByAi()).isFalse();
		assertThat(message().english()).startsWith("Extremely dangerous");
	}

	@Test
	void keepsTheFixedTextIfClaudeGetsATimeWrong() throws Exception {
		AlertFacts alert = alert(HeatLevel.DANGER, 4);
		AlertMessage fixed = message();
		this.ai.claudeStops("end_turn", texts(fixed.english().replaceAll("\\d\\d:00", "03:30"), fixed.bangla()));
		tellAndWait(alert);
		await().during(Duration.ofMillis(300)).until(() -> !message().writtenByAi());
	}

	@Test
	void spendsNothingOnHeatThatIsOver() throws Exception {
		this.events.send(Events.ALERT_CHANGED, List.of(new AlertFacts(9, 1, HeatLevel.DANGER, 44,
				this.start.minus(9, ChronoUnit.HOURS), this.start.minus(5, ChronoUnit.HOURS), "Asia/Dhaka")));
		tellAndWait(alert(HeatLevel.DANGER, 4)); // messages are handled in order
		assertThat(this.ai.claudeRequests).hasSize(1);
	}

	@Test
	void asksClaudeInTheRightForm() throws Exception {
		tellAndWait(alert(HeatLevel.DANGER, 4));
		JsonNode request = this.ai.claudeRequests.getFirst();
		assertThat(request.at("/output_config/format/type").asString()).isEqualTo("json_schema");
		assertThat(request.at("/output_config/effort").asString()).isEqualTo("low");
		assertThat(request.has("temperature")).isFalse(); // the model would reject it
	}

	@Test
	void asksCoreWhoMaySeeAnAlert() throws Exception {
		alert(HeatLevel.DANGER, 4);
		String stranger = this.core.signIn(2, 2, Role.COMPANY_ADMIN, "Eve");
		this.mvc.perform(get("/api/v1/alerts/5/message").header(HttpHeaders.AUTHORIZATION, "Bearer " + stranger))
			.andExpect(status().isNotFound());
		this.mvc.perform(get("/api/v1/alerts/5/message")).andExpect(status().isUnauthorized());
	}

	private AlertFacts alert(HeatLevel level, int hours) {
		return this.core.alert(5, 1, level, this.start, this.start.plus(hours, ChronoUnit.HOURS), true,
				this.supervisor);
	}

	private void tellAndWait(AlertFacts alert) {
		this.events.send(Events.ALERT_CHANGED, List.of(alert));
		await().atMost(Duration.ofSeconds(10)).until(() -> !this.ai.claudeRequests.isEmpty());
	}

	private AlertMessage message() throws Exception {
		return JSON.readValue(this.mvc
			.perform(get("/api/v1/alerts/5/message").header(HttpHeaders.AUTHORIZATION, "Bearer " + this.supervisor))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8), AlertMessage.class);
	}

	private static String texts(String english, String bangla) {
		return JSON.writeValueAsString(Map.of("english", english, "bangla", bangla));
	}

}
