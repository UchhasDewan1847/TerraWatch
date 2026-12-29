package com.terrawatch.alerts;

import java.time.Duration;

import com.terrawatch.IntegrationTest;
import com.terrawatch.risk.RiskService;
import com.terrawatch.testing.TestClock;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static com.terrawatch.alerts.AlertScenario.DANGER;
import static com.terrawatch.alerts.AlertScenario.EXTREME_DANGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The confirm-and-escalate rules. These tests describe how WorkSafe behaves. */
@IntegrationTest
@Transactional
class AlertFlowTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	RiskService risks;

	@Autowired
	AlertJobs jobs;

	@Autowired
	TestClock clock;

	@Autowired
	EntityManager entities;

	AlertScenario scenario;

	@BeforeEach
	void setUp() throws Exception {
		this.scenario = new AlertScenario(this.mvc, this.jdbc, this.risks, this.clock);
	}

	@AfterEach
	void resetClock() {
		this.clock.reset();
	}

	@Test
	void coolWeatherOpensNoAlert() {
		this.scenario.forecast(25, 1, 5);

		assertThat(this.scenario.events()).isEmpty();
	}

	@Test
	void heatIsAnnouncedOnlyWhenItIsNear() {
		this.scenario.forecast(DANGER, 6, 10);
		assertThat(this.scenario.events()).isEmpty();

		this.clock.advance(Duration.ofHours(4));
		this.scenario.forecast(DANGER, 2, 6);
		assertThat(events()).containsExactly("OPENED", "NOTIFIED Supervisor");
	}

	@Test
	void repeatedForecastsDoNotCreateMoreAlerts() {
		this.scenario.forecast(DANGER, 1, 5);
		this.scenario.forecast(DANGER, 1, 5);
		this.scenario.forecast(DANGER, 1, 6);

		assertThat(events()).containsExactly("OPENED", "NOTIFIED Supervisor");
		assertThat(this.scenario.messagesTo()).containsExactly("Supervisor");
	}

	@Test
	void unconfirmedAlertEscalatesUntilNobodyIsLeft() {
		this.scenario.forecast(DANGER, 1, 5);

		runJobsAfter(Duration.ofMinutes(14));
		assertThat(this.scenario.messagesTo()).containsExactly("Supervisor");

		runJobsAfter(Duration.ofMinutes(1));
		runJobsAfter(Duration.ZERO);
		assertThat(this.scenario.messagesTo()).containsExactly("Supervisor", "Manager");

		runJobsAfter(Duration.ofMinutes(15));
		runJobsAfter(Duration.ofMinutes(15));
		assertThat(events()).containsExactly("OPENED", "NOTIFIED Supervisor", "ESCALATED Manager", "NOBODY_LEFT");
	}

	@Test
	void confirmingStopsTheEscalation() throws Exception {
		this.scenario.forecast(DANGER, 1, 5);

		this.scenario.acknowledge(this.scenario.supervisor, "DANGER")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.state").value("ACKNOWLEDGED"))
			.andExpect(jsonPath("$.acknowledgedByName").value("Supervisor"));

		runJobsAfter(Duration.ofMinutes(20));
		assertThat(events()).containsExactly("OPENED", "NOTIFIED Supervisor", "ACKNOWLEDGED Supervisor");
	}

	@Test
	void onlyTheFirstConfirmationCounts() throws Exception {
		this.scenario.forecast(DANGER, 1, 5);
		this.scenario.acknowledge(this.scenario.supervisor, "DANGER");

		this.scenario.acknowledge(this.scenario.supervisor, "DANGER").andExpect(status().isOk());
		this.scenario.acknowledge(this.scenario.manager, "DANGER")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("Already confirmed by Supervisor"));
	}

	@Test
	void risingRiskMustBeConfirmedAgain() throws Exception {
		this.scenario.forecast(DANGER, 1, 5);
		this.scenario.acknowledge(this.scenario.supervisor, "DANGER");
		this.clock.advance(Duration.ofMinutes(5));

		this.scenario.forecast(EXTREME_DANGER, 1, 5);

		this.scenario.acknowledge(this.scenario.supervisor, "DANGER")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("The risk has risen to extreme danger. Please look again"));
		this.scenario.acknowledge(this.scenario.supervisor, "EXTREME_DANGER").andExpect(status().isOk());
		assertThat(events()).containsExactly("OPENED", "NOTIFIED Supervisor", "ACKNOWLEDGED Supervisor",
				"LEVEL_RAISED", "NOTIFIED Supervisor", "ACKNOWLEDGED Supervisor");
	}

	@Test
	void alertClosesWhenTheForecastImproves() {
		this.scenario.forecast(DANGER, 1, 5);
		this.scenario.forecast(20, 0, 48);

		assertThat(events()).endsWith("CLOSED");
		assertThat(closeReason()).isEqualTo("RISK_PASSED");
	}

	@Test
	void closedAlertRecordsWhetherAnyoneConfirmed() throws Exception {
		this.scenario.forecast(DANGER, 1, 3);
		runJobsAfter(Duration.ofHours(4));
		assertThat(closeReason()).isEqualTo("UNCONFIRMED");

		this.scenario.forecast(DANGER, 1, 3);
		this.scenario.acknowledge(this.scenario.manager, "DANGER");
		runJobsAfter(Duration.ofHours(4));
		assertThat(closeReason()).isEqualTo("CONFIRMED");
		this.scenario.acknowledge(this.scenario.manager, "DANGER").andExpect(status().isConflict());
	}

	@Test
	void contactAddedLaterIsStillTold() throws Exception {
		this.scenario.setContacts();
		this.scenario.forecast(DANGER, 1, 5);
		assertThat(events()).containsExactly("OPENED", "NOBODY_LEFT");

		this.scenario.forecast(DANGER, 1, 5);
		this.scenario.setContacts(this.scenario.managerId);
		this.scenario.forecast(DANGER, 1, 5);
		assertThat(events()).containsExactly("OPENED", "NOBODY_LEFT", "NOTIFIED Manager");
	}

	@Test
	void deletingASiteKeepsItsAlertHistory() throws Exception {
		this.scenario.forecast(DANGER, 1, 5);
		this.scenario.call(HttpMethod.DELETE, "/sites/" + this.scenario.siteId, this.scenario.admin, null)
			.andExpect(status().isNoContent());

		assertThat(closeReason()).isEqualTo("SITE_DELETED");
		this.scenario.call(HttpMethod.GET, "/alerts?active=false", this.scenario.admin, null)
			.andExpect(jsonPath("$.content[0].siteName").value("Factory"));
	}

	@Test
	void alertsAreOnlyVisibleToTheRightPeople() throws Exception {
		this.scenario.forecast(DANGER, 1, 5);
		String list = "/alerts";
		String events = "/alerts/" + this.scenario.alertId() + "/events";
		String stranger = com.jayway.jsonpath.JsonPath
			.read(this.scenario.call(HttpMethod.POST, "/auth/register", null, """
					{"companyName":"Other","country":"ES","fullName":"X","email":"x@other.test","password":"correct-password"}""")
				.andReturn()
				.getResponse()
				.getContentAsString(), "$.accessToken");

		this.scenario.call(HttpMethod.GET, list, this.scenario.supervisor, null)
			.andExpect(jsonPath("$.content", hasSize(1)));
		this.scenario.call(HttpMethod.GET, events, this.scenario.supervisor, null)
			.andExpect(jsonPath("$[*].type", contains("OPENED", "NOTIFIED")));

		this.scenario.call(HttpMethod.GET, list, stranger, null).andExpect(jsonPath("$.content", empty()));
		this.scenario.call(HttpMethod.GET, events, stranger, null).andExpect(status().isNotFound());
		this.scenario.acknowledge(stranger, "DANGER").andExpect(status().isNotFound());
		this.scenario.call(HttpMethod.GET, "/sites/" + this.scenario.siteId + "/risk", stranger, null)
			.andExpect(status().isNotFound());
		this.scenario.call(HttpMethod.GET, "/sites/risk", stranger, null).andExpect(jsonPath("$.*", empty()));

		this.scenario.setContacts(this.scenario.managerId);
		this.scenario.call(HttpMethod.GET, list, this.scenario.supervisor, null)
			.andExpect(jsonPath("$.content", empty()));
		this.scenario.acknowledge(this.scenario.supervisor, "DANGER").andExpect(status().isNotFound());
	}

	@Test
	void riskForecastCoversTheNext24Hours() throws Exception {
		this.scenario.forecast(DANGER, 1, 5);

		this.scenario.call(HttpMethod.GET, "/sites/" + this.scenario.siteId + "/risk", this.scenario.supervisor, null)
			.andExpect(jsonPath("$", hasSize(24)))
			.andExpect(jsonPath("$[0].level").value("LOW"))
			.andExpect(jsonPath("$[1].level").value("DANGER"));
		String site = "$['" + this.scenario.siteId + "']";
		this.scenario.call(HttpMethod.GET, "/sites/risk", this.scenario.supervisor, null)
			.andExpect(jsonPath(site, hasSize(24)))
			.andExpect(jsonPath(site + "[1].level").value("DANGER"));
	}

	private void runJobsAfter(Duration duration) {
		this.clock.advance(duration);
		this.entities.flush();
		this.jobs.run();
	}

	private java.util.List<String> events() {
		this.entities.flush();
		return this.scenario.events();
	}

	private String closeReason() {
		this.entities.flush();
		return this.jdbc.sql("select close_reason from alert where id = ?")
			.param(this.scenario.alertId())
			.query(String.class)
			.single();
	}

}
