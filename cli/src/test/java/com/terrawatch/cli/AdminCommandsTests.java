package com.terrawatch.cli;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AdminCommandsTests {

	private static final String API = "http://localhost:8080/api/v1";

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	@Test
	void signsInFromTheSettingsAndShowsJobs() {
		expectLogin();
		this.server.expect(requestTo(API + "/admin/jobs"))
			.andExpect(header("Authorization", "Bearer secret-token"))
			.andRespond(withSuccess("""
					[{"id":7,"job":"historyLoad","status":"COMPLETED","parameters":{"to":"b","from":"a"},
					  "startedAt":"2026-01-01T00:00:00Z","endedAt":"2026-01-01T00:01:05Z","written":3,"skipped":0,"problem":null},
					 {"id":6,"job":"csvImport","status":"FAILED","parameters":{},"startedAt":null,"endedAt":null,
					  "written":0,"skipped":0,"problem":"no space"}]""", MediaType.APPLICATION_JSON));

		List<String> lines = commands("me@test", "pw").jobs().lines().toList();

		assertThat(lines).hasSize(3);
		assertThat(lines.get(1)).contains("COMPLETED", "65", "from=a to=b");
		assertThat(lines.get(2)).endsWith("no space");
		assertThat(lines.get(2).indexOf("FAILED")).isEqualTo(lines.get(0).indexOf("STATUS"));
	}

	@Test
	void sendsDatesAndLeavesTheEndToTheServer() {
		expectLogin();
		this.server.expect(requestTo(API + "/admin/history-loads"))
			.andExpect(content().json("{\"from\":\"2024-01-01\",\"to\":null}"))
			.andRespond(withSuccess("{\"id\":9}", MediaType.APPLICATION_JSON));

		assertThat(commands("me@test", "pw").loadHistory("2024-01-01", null)).startsWith("Started job 9");
	}

	@Test
	void repeatsTheServersReason() {
		expectLogin();
		this.server.expect(requestTo(API + "/admin/jobs/3/restart"))
			.andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_PROBLEM_JSON)
				.body("{\"status\":409,\"detail\":\"Only a failed job can be restarted\"}"));

		assertThatIllegalStateException().isThrownBy(() -> commands("me@test", "pw").restart("3"))
			.withMessage("Only a failed job can be restarted");
	}

	@Test
	void acceptsAnEmptyAnswer() {
		expectLogin();
		this.server.expect(requestTo(API + "/admin/earthquakes/replay")).andRespond(withStatus(HttpStatus.ACCEPTED));

		assertThat(commands("me@test", "pw").replayEarthquakes()).startsWith("Started");
	}

	@Test
	void asksForASignIn() {
		assertThatIllegalStateException().isThrownBy(() -> commands("", "").jobs())
			.withMessageContaining("login <email>");
	}

	@Test
	void neverSendsAPasswordUnprotected() {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new ServerProperties(URI.create("http://terrawatch.example"), "", ""))
			.withMessageContaining("https");
	}

	private void expectLogin() {
		this.server.expect(requestTo(API + "/auth/login"))
			.andExpect(content().json("{\"email\":\"me@test\",\"password\":\"pw\"}"))
			.andRespond(withSuccess("{\"accessToken\":\"secret-token\"}", MediaType.APPLICATION_JSON));
	}

	private AdminCommands commands(String email, String password) {
		return new AdminCommands(new ServerClient(this.builder,
				new ServerProperties(URI.create("http://localhost:8080"), email, password)));
	}

}
