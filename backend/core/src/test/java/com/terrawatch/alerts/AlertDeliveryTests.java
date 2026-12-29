package com.terrawatch.alerts;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.terrawatch.DatabaseCleaner;
import com.terrawatch.EventReceiver;
import com.terrawatch.IntegrationTest;
import com.terrawatch.messages.AlertFacts;
import com.terrawatch.messages.AlertNotification;
import com.terrawatch.messages.Events;
import com.terrawatch.messages.HeatLevel;
import com.terrawatch.outbox.Outbox;
import com.terrawatch.risk.RiskService;
import com.terrawatch.testing.TestClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;

import static com.terrawatch.alerts.AlertScenario.DANGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** Tests that need real commits: messages and people acting at the same time. */
@IntegrationTest
class AlertDeliveryTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	RiskService risks;

	@Autowired
	TestClock clock;

	@Autowired
	DatabaseCleaner database;

	@Autowired
	Outbox outbox;

	@Autowired
	ApplicationContext context;

	@Autowired
	EventReceiver receiver;

	AlertScenario scenario;

	@BeforeEach
	void setUp() throws Exception {
		this.receiver.clear();
		this.scenario = new AlertScenario(this.mvc, this.jdbc, this.risks, this.clock);
	}

	@AfterEach
	void cleanUp() {
		this.database.clean();
	}

	@Test
	void changesAreSentToOtherServicesAfterTheCommit() {
		this.scenario.forecast(DANGER, 1, 5);
		publish();

		AlertNotification notification = this.receiver.next(Events.ALERT_NOTIFICATION, AlertNotification.class);
		assertThat(notification.recipientEmail()).isEqualTo("supervisor@heat.test");
		assertThat(notification.siteName()).isEqualTo("Factory");
		AlertFacts facts = this.receiver.next(Events.ALERT_CHANGED, AlertFacts.class);
		assertThat(facts.id()).isEqualTo(this.scenario.alertId());
		assertThat(facts.level()).isEqualTo(HeatLevel.DANGER);
		assertThat(this.jdbc.sql("select count(*) from outbox_event where published_at is null")
			.query(Long.class)
			.single()).isZero();
	}

	@Test
	void anUnchangedForecastIsNoNews() {
		this.scenario.forecast(DANGER, 1, 5);
		this.scenario.forecast(DANGER, 1, 5);
		assertThat(this.jdbc.sql("select count(*) from outbox_event where type = 'alert.changed'")
			.query(Long.class)
			.single()).isEqualTo(1);
	}

	@Test
	void outboxRefusesToWorkWithoutATransaction() {
		assertThatExceptionOfType(IllegalTransactionStateException.class)
			.isThrownBy(() -> this.outbox.add("test", "payload"));
	}

	@RepeatedTest(5)
	void whenTwoPeopleConfirmAtOnceExactlyOneWins() throws Exception {
		this.scenario.forecast(DANGER, 1, 5);
		CyclicBarrier start = new CyclicBarrier(2);
		try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
			List<Future<Integer>> results = threads
				.invokeAll(List.of(confirm(start, this.scenario.supervisor), confirm(start, this.scenario.manager)));

			assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 409);
		}
		assertThat(this.scenario.events()).filteredOn((event) -> event.startsWith("ACKNOWLEDGED")).hasSize(1);
	}

	private Callable<Integer> confirm(CyclicBarrier start, String token) {
		return () -> {
			start.await();
			return this.scenario.acknowledge(token, "DANGER").andReturn().getResponse().getStatus();
		};
	}

	private void publish() {
		// The relay is private to its module, so it is called by name here
		ReflectionTestUtils.invokeMethod(this.context.getBean("outboxRelay"), "publishWaiting");
	}

}
