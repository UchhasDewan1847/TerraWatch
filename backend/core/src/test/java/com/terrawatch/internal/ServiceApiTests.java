package com.terrawatch.internal;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.terrawatch.DatabaseCleaner;
import com.terrawatch.EventReceiver;
import com.terrawatch.IntegrationTest;
import com.terrawatch.TestApi;
import com.terrawatch.alerts.AlertScenario;
import com.terrawatch.hazards.EarthquakeReport;
import com.terrawatch.hazards.EarthquakeService;
import com.terrawatch.history.WeatherHistory;
import com.terrawatch.messages.AuditEntry;
import com.terrawatch.messages.EventSender;
import com.terrawatch.messages.Events;
import com.terrawatch.messages.SitePlace;
import com.terrawatch.messages.WeatherHour;
import com.terrawatch.messages.WeatherReceived;
import com.terrawatch.messages.WeatherWanted;
import com.terrawatch.risk.HourlyRisk;
import com.terrawatch.risk.RiskService;
import com.terrawatch.testing.TestClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What the other services rely on: questions, messages and live news. */
@IntegrationTest
class ServiceApiTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	RiskService risks;

	@Autowired
	WeatherHistory history;

	@Autowired
	EarthquakeService earthquakes;

	@Autowired
	EventSender events;

	@Autowired
	EventReceiver receiver;

	@Autowired
	TransactionTemplate transactions;

	@Autowired
	TestApi api;

	@Autowired
	TestClock clock;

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
	void alertsAreOnlyShownToTheirPeople() throws Exception {
		this.scenario.forecast(AlertScenario.DANGER, 1, 5);
		String path = "/internal/alerts/" + this.scenario.alertId();
		forUser(path, this.scenario.supervisor).andExpect(status().isOk())
			.andExpect(jsonPath("$.active").value(true))
			.andExpect(jsonPath("$.userName").value("Supervisor"))
			.andExpect(jsonPath("$.facts.level").value("DANGER"))
			.andExpect(jsonPath("$.facts.timezone").value("Asia/Dhaka"));
		forUser(path, this.api.register("eve@other.test")).andExpect(status().isNotFound());
		this.mvc.perform(get(path)).andExpect(status().isUnauthorized());
	}

	@Test
	void backgroundQuestionsNeedTheKey() throws Exception {
		Instant start = this.clock.instant().truncatedTo(ChronoUnit.DAYS);
		this.history.save(this.scenario.siteId, List.of(hour(start, 20), hour(start.plus(2, ChronoUnit.HOURS), 22)));

		forService("/internal/system/sites").andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].id").value(this.scenario.siteId));
		forService("/internal/system/weather")
			.andExpect(jsonPath("$[0].lastHour").value(start.plus(2, ChronoUnit.HOURS).toString()));
		forService("/internal/system/sites/" + this.scenario.siteId + "/temperatures?from=" + start + "&to="
				+ start.plus(1, ChronoUnit.DAYS))
			.andExpect(jsonPath("$.start").value(start.toString()))
			.andExpect(jsonPath("$.values[0]").value(20.0))
			.andExpect(jsonPath("$.values[1]").isEmpty())
			.andExpect(jsonPath("$.values[2]").value(22.0));
		this.mvc.perform(get("/internal/system/sites").header("X-Internal-Key", "wrong"))
			.andExpect(status().isUnauthorized());
		forUser("/internal/system/sites", this.scenario.admin).andExpect(status().isForbidden());
	}

	@Test
	void everyoneMayReadThePublicKeyButNothingMore() throws Exception {
		this.mvc.perform(get("/internal/keys"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.keys[0].n").isNotEmpty())
			.andExpect(jsonPath("$.keys[0].d").doesNotExist());
	}

	@Test
	void aForecastFromOutsideOpensAnAlert() {
		Instant hour = this.clock.instant().truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS);
		this.events.send(Events.WEATHER_RECEIVED,
				List.of(new WeatherReceived(this.scenario.siteId, List.of(new WeatherHour(hour, 38, 50)))));

		await().atMost(Duration.ofSeconds(10))
			.until(() -> this.jdbc.sql("select count(*) from alert").query(Long.class).single() == 1);
	}

	@Test
	void newSitesAskForTheirForecast() throws Exception {
		int id = this.api.createSite(this.scenario.admin, "New", "Asia/Dhaka");
		ReflectionTestUtils.invokeMethod(this.context.getBean("outboxRelay"), "publishWaiting");

		WeatherWanted first = this.receiver.next(Events.WEATHER_WANTED, WeatherWanted.class);
		WeatherWanted second = this.receiver.next(Events.WEATHER_WANTED, WeatherWanted.class);
		assertThat(List.of(first, second)).flatExtracting(WeatherWanted::sites)
			.extracting(SitePlace::id)
			.contains((long) id);
	}

	@Test
	void otherServicesWriteIntoTheAuditLog() {
		this.events.send(Events.AUDIT, List.of(new AuditEntry(5L, "EMAILS_REPLAYED", null, this.clock.instant())));

		await().atMost(Duration.ofSeconds(10))
			.until(() -> this.jdbc.sql("select count(*) from audit_log where action = 'EMAILS_REPLAYED' and user_id = 5")
				.query(Long.class)
				.single() == 1);
	}

	@Test
	void openPagesHearAboutEveryAlertChange() throws Exception {
		long company = this.jdbc.sql("select min(id) from company").query(Long.class).single();
		this.scenario.forecast(AlertScenario.DANGER, 1, 5);
		awaitNews(1);
		this.scenario.acknowledge(this.scenario.supervisor, "DANGER");
		awaitNews(2);

		assertThat(this.receiver.news()).containsOnly("/topic/companies/" + company + "/alerts {\"changed\":true}");
	}

	@Test
	void undoneChangesAreNotAnnounced() {
		Instant now = this.clock.instant();
		this.transactions.executeWithoutResult((status) -> {
			this.earthquakes.recordAll(List.of(quake("undone", now)));
			status.setRollbackOnly();
		});
		this.earthquakes.recordAll(List.of(quake("kept", now), quake("old", now.minusSeconds(7200))));
		awaitNews(2);

		assertThat(this.receiver.news()).hasSize(2)
			.anyMatch((news) -> news.contains("\"place\":\"kept\"") && news.contains("\"news\":true"))
			.anyMatch((news) -> news.contains("\"place\":\"old\"") && news.contains("\"news\":false"));
	}

	private void awaitNews(int count) {
		await().atMost(Duration.ofSeconds(10)).until(() -> this.receiver.news().size() >= count);
	}

	private ResultActions forUser(String path, String token) throws Exception {
		return this.mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private ResultActions forService(String path) throws Exception {
		return this.mvc.perform(get(path).header("X-Internal-Key", "only-for-local-development"));
	}

	private static HourlyRisk hour(Instant hour, double temperature) {
		return HourlyRisk.from(new WeatherHour(hour, temperature, 50));
	}

	private static EarthquakeReport quake(String place, Instant at) {
		return new EarthquakeReport(place, 5.0, place, 10.0, 23.8, 90.4, at, at);
	}

}
