package com.terrawatch.reports;

import com.terrawatch.DatabaseCleaner;
import com.terrawatch.FakeWeatherArchive;
import com.terrawatch.IntegrationTest;
import com.terrawatch.TestApi;
import com.terrawatch.testing.TestClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ReportTests {

	@Autowired
	TestApi api;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	DatabaseCleaner database;

	@Autowired
	FakeWeatherArchive archive;

	@Autowired
	TestClock clock;

	private String admin;

	private String operator;

	private int site;

	@BeforeEach
	void setUp() throws Exception {
		this.clock.reset();
		this.database.clean();
		this.archive.reset();
		this.operator = this.api.platformAdmin();
		this.admin = this.api.register("admin@report.test");
		this.site = this.api.createSite(this.admin, "Factory", "Asia/Dhaka");
	}

	@AfterEach
	void cleanUp() {
		this.api.awaitJobs();
		this.database.clean();
	}

	@Test
	void combinesWeatherAlertsAndIncidentsWithoutAnyoneAsking() throws Exception {
		// Dangerous from 12:00 to 16:00 in Dhaka, see FakeWeatherArchive
		this.api.call(HttpMethod.POST, "/admin/history-loads", this.operator,
				"{\"from\":\"2024-04-30\",\"to\":\"2024-05-31\"}")
			.andExpect(status().isAccepted());
		this.api.awaitJobs();
		addAlert("2024-05-10 06:00+00", "'2024-05-10 05:30+00'", "CONFIRMED");
		addAlert("2024-05-11 06:00+00", "null", "UNCONFIRMED");
		addAlert("2024-05-12 06:00+00", "null", "RISK_PASSED");
		this.api.upload(this.admin, "INCIDENTS", """
				reference,site,occurred_at,type,lost_days,description
				1,Factory,2024-05-10 12:40,HEAT_ILLNESS,3,
				2,Factory,2024-05-10 09:00,INJURY,1,
				3,Factory,2024-06-01 00:10,INJURY,9,Already June in Dhaka but still May in UTC
				""").andExpect(status().isAccepted());
		this.api.awaitJobs();

		this.api.call(HttpMethod.GET, "/reports", this.admin, null)
			.andExpect(jsonPath("$", contains("2024-06", "2024-05", "2024-04")));
		this.api.call(HttpMethod.GET, "/reports/2024-05", this.admin, null)
			.andExpect(jsonPath("$.sites", hasSize(1)))
			// The last 6 hours of the UTC month already belong to June in Dhaka
			.andExpect(jsonPath("$.sites[0].knownHours").value(31 * 24))
			.andExpect(jsonPath("$.sites[0].hotHours").value(31 * 4))
			.andExpect(jsonPath("$.sites[0].alerts").value(3))
			.andExpect(jsonPath("$.sites[0].confirmed").value(1))
			.andExpect(jsonPath("$.sites[0].unconfirmed").value(1))
			.andExpect(jsonPath("$.sites[0].avgMinutesToConfirm").value(30.0))
			.andExpect(jsonPath("$.sites[0].incidents").value(2))
			.andExpect(jsonPath("$.sites[0].incidentsInHeat").value(1))
			.andExpect(jsonPath("$.sites[0].lostDays").value(4));
		this.api.call(HttpMethod.GET, "/reports/2024-06", this.admin, null)
			.andExpect(jsonPath("$.sites[0].incidents").value(1))
			.andExpect(jsonPath("$.sites[0].knownHours").value(6));
	}

	@Test
	void reportsStayInsideTheCompany() throws Exception {
		this.api.upload(this.admin, "INCIDENTS",
				"reference,site,occurred_at,type,lost_days,description\n1,Factory,2024-05-10 12:40,INJURY,0,\n");
		this.api.awaitJobs();
		String other = this.api.register("admin@other.test");

		this.api.call(HttpMethod.GET, "/reports", other, null).andExpect(jsonPath("$", empty()));
		this.api.call(HttpMethod.GET, "/reports/2024-05", other, null).andExpect(status().isNotFound());
		this.api.call(HttpMethod.GET, "/reports/2024-05", this.operator, null).andExpect(status().isForbidden());
	}

	private void addAlert(String startsAt, String acknowledgedAt, String closeReason) {
		this.jdbc.sql("""
				insert into alert (company_id, site_id, site_name, timezone, state, level, peak_heat_index_c, starts_at,
				                   ends_at, opened_at, round_started_at, acknowledged_at, close_reason, version)
				select company_id, id, name, timezone, 'CLOSED', 'DANGER', 45, s, s + interval '4 hours',
				       s - interval '1 hour', s, %s, ?, 0
				from site, (values (cast(? as timestamptz))) as t(s) where id = ?
				""".formatted(acknowledgedAt)).params(closeReason, startsAt, this.site).update();
	}

}
