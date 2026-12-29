package com.terrawatch.notification;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.jayway.jsonpath.JsonPath;
import com.terrawatch.IntegrationTest;
import com.terrawatch.messages.AuditEntry;
import com.terrawatch.messages.Events;
import com.terrawatch.security.Role;
import com.terrawatch.testing.FakeCore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** From the message of the core service to the inbox. */
@IntegrationTest
@Import(AlertEmailTests.AuditReceiver.class)
class AlertEmailTests {

	private static final String LATER = "2999-01-01T01:00:00Z";

	@Autowired
	MockMvc mvc;

	@Autowired
	RabbitTemplate rabbit;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	FakeCore core;

	@Autowired
	AuditReceiver audit;

	@Value("${test.mailpit-url}")
	String mailpitUrl;

	RestClient mailpit;

	@BeforeEach
	void setUp() {
		this.mailpit = RestClient.create(this.mailpitUrl);
		this.mailpit.delete().uri("/api/v1/messages").retrieve().toBodilessEntity();
		this.jdbc.sql("delete from sent_notification").update();
	}

	@Test
	void aRepeatedMessageSendsOneEmail() {
		sendAlert("outbox-1", "supervisor@heat.test", LATER);
		sendAlert("outbox-1", "supervisor@heat.test", LATER);
		await().atMost(Duration.ofSeconds(10)).until(() -> !subjects("supervisor@heat.test").isEmpty());

		await().during(Duration.ofSeconds(1))
			.atMost(Duration.ofSeconds(5))
			.untilAsserted(() -> assertThat(subjects("supervisor@heat.test"))
				.containsExactly("Heat alert for Factory: danger"));
	}

	@Test
	void messageThatKeepsFailingIsSetAside() {
		sendAlert("broken", "not an address", LATER);

		Message failed = this.rabbit.receive(NotificationQueues.EMAIL_FAILED, 10_000);

		assertThat(failed).isNotNull();
		assertThat(failed.getMessageProperties().getMessageId()).isEqualTo("broken");
		assertThat(this.jdbc.sql("select count(*) from sent_notification").query(Long.class).single()).isZero();
	}

	@Test
	void failedEmailsCanBeReplayedUnlessTheHeatIsOver() throws Exception {
		String operator = this.core.signIn(9, 1, Role.PLATFORM_ADMIN, "Operator");
		// Straight into the failed queue, as if the mail server had been down for hours
		send("", NotificationQueues.EMAIL_FAILED, "late", "late@heat.test", "2026-01-01T01:00:00Z");
		send("", NotificationQueues.EMAIL_FAILED, "useful", "useful@heat.test", LATER);
		await().untilAsserted(
				() -> call(HttpMethod.GET, "", operator).andExpect(jsonPath("$.waiting").value(2)));

		call(HttpMethod.POST, "/replay", this.core.signIn(1, 1, Role.COMPANY_ADMIN, "Admin"))
			.andExpect(status().isForbidden());
		call(HttpMethod.POST, "/replay", operator).andExpect(jsonPath("$.replayed").value(1))
			.andExpect(jsonPath("$.expired").value(1));

		await().atMost(Duration.ofSeconds(10)).until(() -> subjects("useful@heat.test").size() == 1);
		assertThat(subjects("late@heat.test")).isEmpty();
		call(HttpMethod.GET, "", operator).andExpect(jsonPath("$.waiting").value(0));
		AuditEntry entry = this.audit.entries.poll(10, TimeUnit.SECONDS);
		assertThat(entry.action()).isEqualTo("EMAILS_REPLAYED");
		assertThat(entry.userId()).isEqualTo(9);
	}

	private void sendAlert(String id, String email, String endsAt) {
		send(Events.EXCHANGE, Events.ALERT_NOTIFICATION, id, email, endsAt);
	}

	private void send(String exchange, String key, String id, String email, String endsAt) {
		String payload = """
				{"alertId":1,"recipientName":"X","recipientEmail":"%s","escalated":false,"siteName":"Factory",
				 "timezone":"UTC","level":"DANGER","peakHeatIndexC":45,"startsAt":"2026-01-01T00:00:00Z",
				 "endsAt":"%s"}""".formatted(email, endsAt);
		this.rabbit.send(exchange, key,
				MessageBuilder.withBody(payload.getBytes(StandardCharsets.UTF_8))
					.setContentType("application/json")
					.setMessageId(id)
					.setHeader("x-death", "earlier failures")
					.build());
	}

	private ResultActions call(HttpMethod method, String path, String token) throws Exception {
		return this.mvc.perform(request(method, "/api/v1/admin/failed-emails" + path).header(HttpHeaders.AUTHORIZATION,
				"Bearer " + token));
	}

	private List<String> subjects(String recipient) {
		String body = this.mailpit.get().uri("/api/v1/search?query=to:{to}", recipient).retrieve().body(String.class);
		return JsonPath.read(body, "$.messages[*].Subject");
	}

	/** Takes the place of the core service. */
	@TestConfiguration(proxyBeanMethods = false)
	static class AuditReceiver {

		final BlockingQueue<AuditEntry> entries = new LinkedBlockingQueue<>();

		@RabbitListener(bindings = @QueueBinding(value = @Queue,
				exchange = @Exchange(name = Events.EXCHANGE, type = "topic"), key = Events.AUDIT))
		void receive(AuditEntry entry) {
			this.entries.add(entry);
		}

	}

}
