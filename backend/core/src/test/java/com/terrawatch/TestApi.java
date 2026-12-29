package com.terrawatch;

import java.time.Duration;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Shortcuts for tests that use the API as a user would. */
@Component
public class TestApi {

	private static final String PASSWORD = "correct-password";

	private final MockMvc mvc;

	private final JdbcClient jdbc;

	private final EntityManager entities;

	TestApi(MockMvc mvc, JdbcClient jdbc, EntityManager entities) {
		this.mvc = mvc;
		this.jdbc = jdbc;
		this.entities = entities;
	}

	/** Creates a company and returns its administrator's access token. */
	public String register(String email) throws Exception {
		return read(call(HttpMethod.POST, "/auth/register", null, """
				{"companyName":"Co","country":"BD","fullName":"Admin","email":"%s","password":"%s"}"""
			.formatted(email, PASSWORD)), "$.accessToken");
	}

	public String login(String email) throws Exception {
		return read(call(HttpMethod.POST, "/auth/login", null,
				"{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)), "$.accessToken");
	}

	public String platformAdmin() throws Exception {
		register("operator@platform.test");
		this.jdbc.sql("update app_user set role = 'PLATFORM_ADMIN' where email = 'operator@platform.test'").update();
		this.entities.clear(); // or a test in one transaction would still see the old role
		return login("operator@platform.test");
	}

	public ResultActions createUser(String admin, String email, String role) throws Exception {
		return call(HttpMethod.POST, "/users", admin, """
				{"email":"%s","fullName":"Someone","password":"%s","role":"%s"}""".formatted(email, PASSWORD, role));
	}

	public int createSite(String admin, String name, String timezone) throws Exception {
		return read(call(HttpMethod.POST, "/sites", admin, """
				{"name":"%s","latitude":24,"longitude":90,"timezone":"%s","alertLevel":"DANGER","contactIds":[]}"""
			.formatted(name, timezone)), "$.id");
	}

	public ResultActions upload(String token, String type, String csv) throws Exception {
		return upload(token, type, csv.getBytes(UTF_8));
	}

	public ResultActions upload(String token, String type, byte[] content) throws Exception {
		return this.mvc.perform(multipart("/api/v1/imports").file(new MockMultipartFile("file", "old.csv", "text/csv", content))
			.param("type", type)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	public ResultActions call(HttpMethod method, String path, String token, String body) throws Exception {
		var builder = request(method, "/api/v1" + path);
		if (token != null) {
			builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		}
		if (body != null) {
			builder.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return this.mvc.perform(builder);
	}

	/** Waits until no job is running, including jobs started by other jobs. */
	public void awaitJobs() {
		await().atMost(Duration.ofSeconds(20))
			.pollInterval(Duration.ofMillis(50))
			.during(Duration.ofMillis(150))
			.until(() -> this.jdbc.sql("select count(*) from batch_job_execution where end_time is null")
				.query(Long.class)
				.single() == 0);
	}

	public List<String> jobResults(String job) {
		return this.jdbc.sql("""
				select e.status from batch_job_execution e join batch_job_instance i using (job_instance_id)
				where i.job_name = ? order by e.job_execution_id
				""").param(job).query(String.class).list();
	}

	public static <V> V read(ResultActions result, String path) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
	}

}
