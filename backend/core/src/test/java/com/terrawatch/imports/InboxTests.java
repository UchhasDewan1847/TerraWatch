package com.terrawatch.imports;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import com.terrawatch.DatabaseCleaner;
import com.terrawatch.IntegrationTest;
import com.terrawatch.TestApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.util.FileSystemUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@IntegrationTest
class InboxTests {

	@Autowired
	TestApi api;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	DatabaseCleaner database;

	@Autowired
	InboxProperties properties;

	private Path inbox;

	private String admin;

	private long company;

	@BeforeEach
	void setUp() throws Exception {
		this.database.clean();
		this.inbox = this.properties.path();
		for (String outcome : new String[] { "done", "rejected" }) {
			FileSystemUtils.deleteRecursively(this.inbox.resolve(outcome));
		}
		this.admin = this.api.register("admin@inbox.test");
		this.company = this.jdbc.sql("select id from company").query(Long.class).single();
	}

	@AfterEach
	void cleanUp() {
		this.api.awaitJobs();
		this.database.clean();
	}

	@Test
	void importsAFileAndMovesItToDone() throws Exception {
		drop(this.company + "/Sites-2026.CSV",
				"name,latitude,longitude,timezone,alert_level,contacts\nOld mill,1,1,UTC,DANGER,\n");

		awaitFile("done/" + this.company + "/Sites-2026.CSV");
		this.api.awaitJobs();
		this.api.call(HttpMethod.GET, "/sites", this.admin, null)
			.andExpect(jsonPath("$[*].name", contains("Old mill")));
		assertThat(this.inbox.resolve("new/" + this.company + "/Sites-2026.CSV")).doesNotExist();
	}

	@Test
	void explainsWhyAFileWasRejected() throws Exception {
		drop(this.company + "/sites.csv", "wrong,header\n");
		drop(this.company + "/payroll.csv", "name\n");
		drop("999999/sites.csv", "name\n");

		assertThat(awaitFile("rejected/" + this.company + "/sites.csv.reason.txt")).content().contains("Missing: name");
		assertThat(awaitFile("rejected/" + this.company + "/payroll.csv.reason.txt")).content()
			.contains("must start with sites or incidents");
		assertThat(awaitFile("rejected/999999/sites.csv.reason.txt")).content().contains("company id");
		awaitFile("rejected/999999/sites.csv");
		assertThat(this.jdbc.sql("select count(*) from data_import").query(Long.class).single()).isZero();
	}

	private void drop(String name, String content) throws Exception {
		Path file = this.inbox.resolve("new").resolve(name);
		Files.createDirectories(file.getParent());
		// Moved into place, so the application never sees a half-written file
		Path temporary = Files.writeString(this.inbox.resolve("upload.tmp"), content);
		Files.move(temporary, file);
	}

	private Path awaitFile(String name) {
		Path file = this.inbox.resolve(name);
		await().atMost(Duration.ofSeconds(10)).until(() -> Files.exists(file));
		return file;
	}

}
