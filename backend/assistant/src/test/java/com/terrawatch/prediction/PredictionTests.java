package com.terrawatch.prediction;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.terrawatch.FakeAi;
import com.terrawatch.IntegrationTest;
import com.terrawatch.coreapi.TemperatureSeries;
import com.terrawatch.security.Role;
import com.terrawatch.testing.FakeCore;
import com.terrawatch.testing.TestClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class PredictionTests {

	private static final long SITE = 7;

	@Autowired
	MockMvc mvc;

	@Autowired
	FakeCore core;

	@Autowired
	FakeAi ai;

	@Autowired
	PredictionService service;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestClock clock;

	String admin;

	Instant today;

	@BeforeEach
	void setUp() {
		this.core.reset();
		this.ai.reset();
		this.clock.reset();
		this.jdbc.sql("delete from prediction_run").update();
		this.admin = this.core.signIn(1, 1, Role.COMPANY_ADMIN, "Admin");
		this.core.showSite(SITE, this.admin);
		this.today = this.clock.instant().truncatedTo(ChronoUnit.DAYS);
	}

	@AfterEach
	void cleanUp() {
		this.ai.reset();
		this.clock.reset();
	}

	@Test
	void predictsOnceForNewWeather() throws Exception {
		weather(this.today.minus(5, ChronoUnit.DAYS), this.today, 25);
		this.service.catchUp();
		this.service.catchUp();
		assertThat(runs()).isEqualTo(1);
		prediction().andExpect(jsonPath("$.hours", hasSize(24)))
			.andExpect(jsonPath("$.hours[0].time").value(this.today.toString()))
			.andExpect(jsonPath("$.hours[0].temperature").value(30.0))
			.andExpect(jsonPath("$.test.days").value(365))
			.andExpect(jsonPath("$.test.insideRange").value(0.8))
			.andExpect(jsonPath("$.real").isEmpty());
	}

	@Test
	void comparesEarlierPredictionsWithRealWeather() throws Exception {
		weather(this.today.minus(5, ChronoUnit.DAYS), this.today, 25);
		this.service.catchUp();
		weather(this.today, this.today.plus(1, ChronoUnit.DAYS), 31);
		this.clock.advance(Duration.ofDays(1));
		this.service.catchUp();
		assertThat(runs()).isEqualTo(2);
		prediction().andExpect(jsonPath("$.real.hours").value(24))
			.andExpect(jsonPath("$.real.model").value(1.0))
			.andExpect(jsonPath("$.real.yesterday").value(5.0));
	}

	@Test
	void waitsForWeatherAndForTheService() throws Exception {
		this.service.catchUp();
		weather(this.today.minus(9, ChronoUnit.DAYS), this.today.minus(5, ChronoUnit.DAYS), 25);
		this.service.catchUp(); // too old
		weather(this.today.minus(5, ChronoUnit.DAYS), this.today, 25);
		this.ai.mlAnswers(500);
		this.service.catchUp();
		assertThat(runs()).isZero();
		prediction().andExpect(status().isOk()).andExpect(jsonPath("$.hours", hasSize(0)));
		this.ai.reset();
		this.service.catchUp();
		assertThat(runs()).isEqualTo(1);
	}

	@Test
	void remembersWhyThereIsNoPrediction() throws Exception {
		weather(this.today.minus(2, ChronoUnit.DAYS), this.today, 25);
		this.ai.mlAnswers(422);
		this.service.catchUp();
		prediction().andExpect(jsonPath("$.problem").value("Only 3 days of history"))
			.andExpect(jsonPath("$.test").isEmpty());
	}

	@Test
	void hidesSitesOfOtherCompanies() throws Exception {
		String other = this.core.signIn(2, 2, Role.COMPANY_ADMIN, "Eve");
		this.mvc.perform(get(path()).header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
			.andExpect(status().isNotFound());
	}

	@Test
	void forgetsDeletedSitesButNotDuringAnOutage() {
		weather(this.today.minus(5, ChronoUnit.DAYS), this.today, 25);
		this.service.catchUp();
		this.core.breakDown();
		this.service.catchUp();
		assertThat(runs()).isEqualTo(1);
		this.core.reset();
		this.service.catchUp();
		assertThat(runs()).isZero();
	}

	private ResultActions prediction() throws Exception {
		return this.mvc.perform(get(path()).header(HttpHeaders.AUTHORIZATION, "Bearer " + this.admin));
	}

	private static String path() {
		return "/api/v1/sites/" + SITE + "/prediction";
	}

	private long runs() {
		return this.jdbc.sql("select count(*) from prediction_run").query(Long.class).single();
	}

	/** Adds hours to what core knows, or starts again if they do not follow. */
	private void weather(Instant from, Instant to, double temperature) {
		List<Double> added = Collections.nCopies((int) Duration.between(from, to).toHours(), temperature);
		this.core.weather.merge(SITE, new TemperatureSeries(from, added), (old, next) -> {
			if (!old.start().plus(old.values().size(), ChronoUnit.HOURS).equals(from)) {
				return next;
			}
			List<Double> values = new ArrayList<>(old.values());
			values.addAll(added);
			return new TemperatureSeries(old.start(), values);
		});
	}

}
