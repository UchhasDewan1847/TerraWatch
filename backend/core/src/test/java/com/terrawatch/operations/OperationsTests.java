package com.terrawatch.operations;

import com.terrawatch.DatabaseCleaner;
import com.terrawatch.EventReceiver;
import com.terrawatch.IntegrationTest;
import com.terrawatch.TestApi;
import com.terrawatch.alerts.AlertScenario;
import com.terrawatch.messages.Events;
import com.terrawatch.risk.RiskService;
import com.terrawatch.testing.TestClock;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class OperationsTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	RiskService risks;

	@Autowired
	TestClock clock;

	@Autowired
	TestApi api;

	@Autowired
	MeterRegistry metrics;

	@Autowired
	Tracer tracer;

	@Autowired
	EventReceiver receiver;

	@Autowired
	DatabaseCleaner cleaner;

	@Autowired
	ApplicationContext context;

	AlertScenario scenario;

	@BeforeEach
	void setUp() throws Exception {
		this.cleaner.clean();
		this.scenario = new AlertScenario(this.mvc, this.jdbc, this.risks, this.clock);
		this.receiver.clear();
	}

	@AfterEach
	void cleanUp() {
		this.cleaner.clean();
	}

	@Test
	void numbersShowWhetherPeopleAreWarned() throws Exception {
		assertThat(number("terrawatch.sites.without.forecast")).isEqualTo(1);
		assertThat(number("terrawatch.forecast.age")).isZero();

		this.scenario.forecast(AlertScenario.DANGER, 1, 5);
		this.jdbc.sql("update risk_forecast set updated_at = now() - interval '3 hours'").update();
		this.jdbc.sql("update outbox_event set created_at = now() - interval '10 minutes'").update();
		assertThat(number("terrawatch.sites.without.forecast")).isZero();
		assertThat(number("terrawatch.forecast.age")).isBetween(10_800.0, 10_900.0);
		assertThat(number("terrawatch.outbox.age")).isBetween(600.0, 700.0);
		assertThat(number("terrawatch.alerts.unconfirmed")).isEqualTo(1);

		this.scenario.acknowledge(this.scenario.supervisor, "DANGER");
		assertThat(number("terrawatch.alerts.unconfirmed")).isZero();
	}

	@Test
	void prometheusCanReadThemInsideTheNetwork() throws Exception {
		this.mvc.perform(get("/actuator/prometheus"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("terrawatch_outbox_age_seconds")));
		this.mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
	}

	@Test
	void aMessageBelongsToTheTraceThatCausedIt() {
		Span request = this.tracer.nextSpan().name("test").start();
		try (Tracer.SpanInScope scope = this.tracer.withSpan(request)) {
			this.scenario.forecast(AlertScenario.DANGER, 1, 5);
		}
		finally {
			request.end();
		}
		ReflectionTestUtils.invokeMethod(this.context.getBean("outboxRelay"), "publishWaiting");

		Message message = this.receiver.nextMessage(Events.ALERT_NOTIFICATION);
		assertThat(message.getMessageProperties().getHeaders().get("traceparent").toString())
			.contains(request.context().traceId());
	}

	private double number(String name) {
		return this.metrics.get(name).gauge().value();
	}

}
