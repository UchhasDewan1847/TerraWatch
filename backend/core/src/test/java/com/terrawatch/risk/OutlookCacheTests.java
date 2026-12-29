package com.terrawatch.risk;

import com.terrawatch.DatabaseCleaner;
import com.terrawatch.IntegrationTest;
import com.terrawatch.alerts.AlertScenario;
import com.terrawatch.testing.TestClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@IntegrationTest
class OutlookCacheTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	RiskService risks;

	@Autowired
	TestClock clock;

	@Autowired
	DatabaseCleaner cleaner;

	@BeforeEach
	@AfterEach
	void clean() {
		this.cleaner.clean();
	}

	@Test
	void outlookIsKeptUntilANewForecastArrives() throws Exception {
		AlertScenario scenario = new AlertScenario(this.mvc, this.jdbc, this.risks, this.clock);
		scenario.forecast(AlertScenario.DANGER, 0, 24);
		outlook(scenario).andExpect(jsonPath("$[0].level").value("DANGER"));

		// Changed behind the application's back, so an old answer proves the cache works
		this.jdbc.sql("update risk_forecast set level = 'NONE'").update();
		outlook(scenario).andExpect(jsonPath("$[0].level").value("DANGER"));

		scenario.forecast(AlertScenario.EXTREME_DANGER, 0, 24);
		outlook(scenario).andExpect(jsonPath("$[0].level").value("EXTREME_DANGER"));
	}

	private static ResultActions outlook(AlertScenario scenario) throws Exception {
		return scenario.call(HttpMethod.GET, "/sites/" + scenario.siteId + "/risk", scenario.supervisor, null);
	}

}
