package com.terrawatch.history;

import java.time.LocalDate;
import java.util.List;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class HistoryJobTests {

	@Autowired
	TestApi api;

	@Autowired
	HistoryLoads loads;

	@Autowired
	FakeWeatherArchive archive;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	DatabaseCleaner database;

	@Autowired
	TestClock clock;

	private String operator;

	@BeforeEach
	void setUp() throws Exception {
		this.clock.reset();
		this.database.clean();
		this.archive.reset();
		this.operator = this.api.platformAdmin();
		String admin = this.api.register("admin@history.test");
		this.api.createSite(admin, "Dhaka", "Asia/Dhaka");
		this.api.call(HttpMethod.POST, "/sites", admin, """
				{"name":"Seville","latitude":37,"longitude":-6,"timezone":"Europe/Madrid","alertLevel":"DANGER","contactIds":[]}""")
			.andExpect(status().isCreated());
	}

	@AfterEach
	void cleanUp() {
		this.api.awaitJobs();
		this.archive.reset();
		this.database.clean();
	}

	@Test
	void twoCopiesLoadTheLastWeekOnlyOnce() {
		this.loads.loadLastWeek();
		this.loads.loadLastWeek(); // as the second copy does at the same moment
		this.api.awaitJobs();

		assertThat(this.jdbc.sql("select count(*) from batch_job_execution e join batch_job_instance i using (job_instance_id) "
				+ "where i.job_name = 'historyLoad'").query(Long.class).single()).isEqualTo(1);
	}

	@Test
	void loadsEveryHourOfEverySiteYearByYear() throws Exception {
		load("2023-12-30", "2025-01-02");

		assertThat(this.archive.requests).containsExactlyInAnyOrder("24.0 2023-12-30", "24.0 2024-01-01",
				"24.0 2025-01-01", "37.0 2023-12-30", "37.0 2024-01-01", "37.0 2025-01-01");
		assertThat(rows()).isEqualTo(2 * 24 * (2 + 366 + 2));
		assertThat(this.jdbc.sql("select count(*) from weather_reading_2024").query(Long.class).single())
			.isEqualTo(2 * 24 * 366);
		assertThat(this.jdbc.sql("select count(*) from weather_reading where level = 'DANGER'")
			.query(Long.class)
			.single()).isEqualTo(2 * 4 * (2 + 366 + 2));
	}

	@Test
	void loadingAgainReplacesInsteadOfAdding() throws Exception {
		load("2024-03-01", "2024-03-02");
		load("2024-03-02", "2024-03-03");

		assertThat(rows()).isEqualTo(2 * 24 * 3);
	}

	@Test
	void aShortProblemIsRetried() throws Exception {
		this.archive.failWhen((request) -> request.startsWith("24") && this.archive.requests.stream()
			.filter(request::equals)
			.count() < 3);

		load("2024-03-01", "2024-03-01");

		assertThat(this.api.jobResults(HistoryJob.NAME)).containsExactly("COMPLETED");
		assertThat(rows()).isEqualTo(2 * 24);
	}

	@Test
	void aRestartOnlyLoadsWhatIsMissing() throws Exception {
		this.archive.failWhen("24.0 2024-01-01"::equals);
		load("2023-12-31", "2025-01-01");

		assertThat(this.api.jobResults(HistoryJob.NAME)).containsExactly("FAILED");
		// Seville is complete, although Dhaka failed
		assertThat(rows()).isEqualTo(24 * (1 + 366 + 1) + 24);
		this.api.call(HttpMethod.GET, "/admin/jobs", this.operator, null)
			.andExpect(jsonPath("$[?(@.job=='historyLoad')].problem", contains(containsString("503"))));

		this.archive.reset();
		int run = TestApi.<List<Integer>>read(this.api.call(HttpMethod.GET, "/admin/jobs", this.operator, null),
				"$[?(@.job=='historyLoad')].id")
			.getFirst();
		this.api.call(HttpMethod.POST, "/admin/jobs/" + run + "/restart", this.operator, null)
			.andExpect(status().isAccepted());
		this.api.awaitJobs();

		assertThat(this.archive.requests).containsExactly("24.0 2024-01-01", "24.0 2025-01-01");
		assertThat(this.api.jobResults(HistoryJob.NAME)).containsExactly("FAILED", "COMPLETED");
		assertThat(rows()).isEqualTo(2 * 24 * (1 + 366 + 1));
	}

	@Test
	void worksWithoutAnySites() throws Exception {
		this.jdbc.sql("delete from site").update();

		load("2024-03-01", "2024-03-01");

		assertThat(this.api.jobResults(HistoryJob.NAME)).containsExactly("COMPLETED");
	}

	@Test
	void refusesDaysThatHaveNoHistoryYet() throws Exception {
		String today = LocalDate.now(this.clock).toString();

		this.api.call(HttpMethod.POST, "/admin/history-loads", this.operator,
				"{\"from\":\"2024-01-01\",\"to\":\"%s\"}".formatted(today))
			.andExpect(status().isBadRequest());
		this.api.call(HttpMethod.POST, "/admin/history-loads", this.operator, "{\"from\":\"1999-01-01\"}")
			.andExpect(status().isBadRequest());
	}

	private void load(String from, String to) throws Exception {
		this.api.call(HttpMethod.POST, "/admin/history-loads", this.operator,
				"{\"from\":\"%s\",\"to\":\"%s\"}".formatted(from, to))
			.andExpect(status().isAccepted());
		this.api.awaitJobs();
	}

	private long rows() {
		return this.jdbc.sql("select count(*) from weather_reading").query(Long.class).single();
	}

}
