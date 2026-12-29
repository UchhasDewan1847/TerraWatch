package com.terrawatch.imports;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.terrawatch.DatabaseCleaner;
import com.terrawatch.IntegrationTest;
import com.terrawatch.TestApi;
import com.terrawatch.testing.TestClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ImportTests {

	private static final String SITE_HEADER = "name,latitude,longitude,timezone,alert_level,contacts\n";

	private static final String INCIDENT_HEADER = "reference,site,occurred_at,type,lost_days,description\n";

	@Autowired
	TestApi api;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	DatabaseCleaner database;

	@Autowired
	TestClock clock;

	private String admin;

	@BeforeEach
	void setUp() throws Exception {
		this.clock.reset();
		this.database.clean();
		this.admin = this.api.register("admin@import.test");
	}

	@AfterEach
	void cleanUp() {
		this.api.awaitJobs();
		this.jdbc.sql("drop trigger if exists disk_problem on site").update();
		this.database.clean();
	}

	@Test
	void importsGoodRowsAndExplainsBadOnes() throws Exception {
		this.api.createUser(this.admin, "boss@import.test", "SAFETY_MANAGER");

		importFile("SITES", SITE_HEADER + """
				Good,23.8,90.4,Asia/Dhaka,danger,BOSS@import.test admin@import.test
				Too few values,23.8
				Bad place,95,90.4,Asia/Dhaka,DANGER,

				Bad zone,23.8,90.4,Dhaka,DANGER,
				Stranger,23.8,90.4,Asia/Dhaka,DANGER,who@else.test
				Bad level,23.8,90.4,Asia/Dhaka,VERY HOT,
				Also good,37.4,-6,Europe/Madrid,extreme caution,
				""");

		latest().andExpect(jsonPath("$[0].status").value("COMPLETED"))
			.andExpect(jsonPath("$[0].added").value(2))
			.andExpect(jsonPath("$[0].rejected").value(5));
		this.api.call(HttpMethod.GET, "/imports/" + latestId() + "/errors", this.admin, null)
			.andExpect(jsonPath("$[*].line", contains(3, 4, 6, 7, 8)))
			.andExpect(jsonPath("$[1].reason").value(containsString("latitude must be less than or equal to 90")))
			.andExpect(jsonPath("$[2].reason").value("timezone must be a region such as Asia/Dhaka"))
			.andExpect(jsonPath("$[3].reason").value(containsString("who@else.test")));
		this.api.call(HttpMethod.GET, "/sites", this.admin, null)
			.andExpect(jsonPath("$[*].name", contains("Also good", "Good")))
			.andExpect(jsonPath("$[1].contacts[*].email", contains("boss@import.test", "admin@import.test")));
	}

	@Test
	void theSameFileTwiceAddsNothing() throws Exception {
		String file = SITE_HEADER + sites(1, 3) + "SITE 1,1,1,UTC,DANGER,\n";

		importFile("SITES", file);
		latest().andExpect(jsonPath("$[0].added").value(3)).andExpect(jsonPath("$[0].alreadyThere").value(1));
		importFile("SITES", file);
		latest().andExpect(jsonPath("$[0].added").value(0)).andExpect(jsonPath("$[0].alreadyThere").value(4));

		assertThat(siteNames()).hasSize(3);
	}

	/** The goal of this phase: the database breaks halfway, and nothing is lost or doubled. */
	@Test
	void aFailedImportContinuesWhereItStopped() throws Exception {
		breakDatabaseAtSite(120); // in the third chunk of 50
		importFile("SITES", SITE_HEADER + "Bad row\n" + sites(1, 175));

		latest().andExpect(jsonPath("$[0].status").value("FAILED")).andExpect(jsonPath("$[0].added").value(99));
		assertThat(siteNames()).hasSize(99);
		List<Long> firstIds = siteIds();

		this.jdbc.sql("drop trigger disk_problem on site").update();
		retry().andExpect(status().isAccepted());
		this.api.awaitJobs();

		latest().andExpect(jsonPath("$[0].status").value("COMPLETED"))
			.andExpect(jsonPath("$[0].added").value(175))
			.andExpect(jsonPath("$[0].alreadyThere").value(0)) // saved rows were not even read again
			.andExpect(jsonPath("$[0].rejected").value(1));
		assertThat(siteNames()).hasSize(175).doesNotHaveDuplicates();
		assertThat(siteIds()).containsAll(firstIds);
		retry().andExpect(status().isConflict());
	}

	@Test
	void incidentsUseTheClockAtTheSite() throws Exception {
		this.api.createSite(this.admin, "Factory", "Asia/Dhaka");

		importFile("INCIDENTS", INCIDENT_HEADER + """
				A-1,factory,2024-05-31 14:30,heat illness,2,"Dizzy, rested in shade"
				A-1,Factory,2024-05-31 14:30,INJURY,0,Same reference
				A-2,Nowhere,2024-05-31 14:30,INJURY,0,
				A-3,Factory,2024-06-31 14:30,INJURY,0,
				A-4,Factory,2999-01-01 00:00,INJURY,0,
				A-5,Factory,2024-05-31 14:30,INJURY,-1,
				""");

		latest().andExpect(jsonPath("$[0].added").value(1))
			.andExpect(jsonPath("$[0].alreadyThere").value(1))
			.andExpect(jsonPath("$[0].rejected").value(4));
		assertThat(this.jdbc.sql("select occurred_at = '2024-05-31 08:30+00' and lost_days = 2 from incident")
			.query(Boolean.class)
			.list()).containsExactly(true);
	}

	@Test
	void theFileIsRemovedAfterTheImport() throws Exception {
		importFile("SITES", SITE_HEADER + sites(1, 1));

		assertThat(this.jdbc.sql("select count(content) from data_import").query(Long.class).single()).isZero();
	}

	@Test
	void unusableFilesAreRefusedAtOnce() throws Exception {
		this.api.upload(this.admin, "SITES", "name,latitude\n")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value(containsString("Missing: longitude")));
		latest().andExpect(jsonPath("$", empty()));
	}

	@Test
	void importsStayInsideTheCompany() throws Exception {
		importFile("SITES", SITE_HEADER + "Bad row\n" + sites(1, 1));
		int id = latestId();
		String other = this.api.register("admin@other.test");

		this.api.call(HttpMethod.GET, "/imports", other, null).andExpect(jsonPath("$", empty()));
		this.api.call(HttpMethod.GET, "/imports/" + id + "/errors", other, null).andExpect(status().isNotFound());
		this.api.call(HttpMethod.POST, "/imports/" + id + "/retry", other, null).andExpect(status().isNotFound());
		// The same site name is free in another company
		this.api.upload(other, "SITES", SITE_HEADER + sites(1, 1));
		this.api.awaitJobs();
		this.api.call(HttpMethod.GET, "/imports", other, null).andExpect(jsonPath("$[0].added").value(1));
	}

	@Test
	void supervisorsCannotImport() throws Exception {
		this.api.createUser(this.admin, "super@import.test", "SUPERVISOR");

		this.api.upload(this.api.login("super@import.test"), "SITES", SITE_HEADER).andExpect(status().isForbidden());
	}

	private void importFile(String type, String csv) throws Exception {
		this.api.upload(this.admin, type, csv).andExpect(status().isAccepted());
		this.api.awaitJobs();
	}

	private ResultActions latest() throws Exception {
		return this.api.call(HttpMethod.GET, "/imports", this.admin, null);
	}

	private int latestId() throws Exception {
		return TestApi.read(latest(), "$[0].id");
	}

	private ResultActions retry() throws Exception {
		return this.api.call(HttpMethod.POST, "/imports/" + latestId() + "/retry", this.admin, null);
	}

	private static String sites(int from, int to) {
		return IntStream.rangeClosed(from, to)
			.mapToObj((i) -> "Site " + i + ",1,1,UTC,DANGER,\n")
			.collect(Collectors.joining());
	}

	private List<String> siteNames() {
		return this.jdbc.sql("select name from site").query(String.class).list();
	}

	private List<Long> siteIds() {
		return this.jdbc.sql("select id from site").query(Long.class).list();
	}

	private void breakDatabaseAtSite(int number) {
		this.jdbc.sql("""
				create or replace function disk_problem() returns trigger language plpgsql as
				'begin raise exception ''no space left on device''; end'
				""").update();
		this.jdbc.sql("""
				create trigger disk_problem before insert on site
				for each row when (new.name = 'Site %d') execute function disk_problem()
				""".formatted(number)).update();
	}

}
