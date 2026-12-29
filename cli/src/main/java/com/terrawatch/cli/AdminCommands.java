package com.terrawatch.cli;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

/** Every command only prints what the server answers. All rules live on the server. */
@Component
class AdminCommands {

	private static final String GROUP = "Platform";

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
		.withZone(ZoneId.systemDefault());

	private final ServerClient server;

	AdminCommands(ServerClient server) {
		this.server = server;
	}

	@Command(name = "login", group = GROUP, description = "Sign in: login <email>")
	String login(@Argument(index = 0, description = "Your email") String email, CommandContext context)
			throws Exception {
		if (email == null || email.isBlank()) {
			throw new IllegalArgumentException("Add your email: login <email>");
		}
		// Asked separately, so the password never appears on screen or in the history
		this.server.login(email, new String(context.inputReader().readPassword("Password: ")));
		return "Signed in";
	}

	@Command(name = "jobs list", group = GROUP, description = "Show the latest background jobs")
	String jobs() {
		List<JobRun> runs = this.server.get("/admin/jobs", new ParameterizedTypeReference<>() {
		});
		if (runs.isEmpty()) {
			return "No jobs have run yet";
		}
		return Table.of(List.of("ID", "JOB", "STATUS", "STARTED", "SECONDS", "WRITTEN", "SKIPPED", "DETAILS"),
				runs.stream().map(AdminCommands::toRow).toList());
	}

	@Command(name = "jobs restart", group = GROUP, description = "Continue a failed job: jobs restart <id>")
	String restart(@Argument(index = 0, description = "The id from jobs list") String id) {
		if (id == null || !id.matches("\\d+")) {
			throw new IllegalArgumentException("Add the id from jobs list: jobs restart <id>");
		}
		return started(this.server.post("/admin/jobs/" + id + "/restart", null, new ParameterizedTypeReference<>() {
		}));
	}

	@Command(name = "history load", group = GROUP,
			description = "Load past weather: history load --from 2023-01-01 [--to 2023-12-31]")
	String loadHistory(@Option(longName = "from", description = "First day", required = true) String from,
			@Option(longName = "to", description = "Last day. Yesterday if left out") String to) {
		return started(this.server.post("/admin/history-loads",
				period(LocalDate.parse(from).toString(), (to != null) ? LocalDate.parse(to).toString() : null),
				new ParameterizedTypeReference<>() {
				}));
	}

	@Command(name = "reports run", group = GROUP,
			description = "Calculate safety reports again: reports run --from 2023-01 [--to 2023-12]")
	String runReports(@Option(longName = "from", description = "First month", required = true) String from,
			@Option(longName = "to", description = "Last month. This month if left out") String to) {
		return started(this.server.post("/admin/reports",
				period(YearMonth.parse(from).toString(), (to != null) ? YearMonth.parse(to).toString() : null),
				new ParameterizedTypeReference<>() {
				}));
	}

	@Command(name = "emails failed", group = GROUP, description = "Count alert emails that could not be sent")
	String failedEmails() {
		Map<String, Integer> answer = this.server.get("/admin/failed-emails", new ParameterizedTypeReference<>() {
		});
		return answer.get("waiting") + " waiting";
	}

	@Command(name = "emails replay", group = GROUP, description = "Send failed alert emails again")
	String replayEmails() {
		Map<String, Integer> answer = this.server.post("/admin/failed-emails/replay", null,
				new ParameterizedTypeReference<>() {
				});
		return "%d will be sent again, %d dropped because the heat is over".formatted(answer.get("replayed"),
				answer.get("expired"));
	}

	@Command(name = "earthquakes replay", group = GROUP,
			description = "Read all earthquakes that Kafka still has once more")
	String replayEarthquakes() {
		this.server.post("/admin/earthquakes/replay", null, new ParameterizedTypeReference<Void>() {
		});
		return "Started. Earthquakes that are already saved stay as they are";
	}

	private static Map<String, String> period(String from, String to) {
		Map<String, String> period = new HashMap<>();
		period.put("from", from);
		period.put("to", to);
		return period;
	}

	private static String started(Map<String, Integer> job) {
		return "Started job " + job.get("id") + ". Follow it with: jobs list";
	}

	private static List<String> toRow(JobRun run) {
		String details = (run.problem() != null) ? run.problem()
				: new TreeMap<>(run.parameters()).entrySet()
					.stream()
					.map((entry) -> entry.getKey() + "=" + entry.getValue())
					.collect(Collectors.joining(" "));
		return List.of(String.valueOf(run.id()), run.job(), run.status(),
				(run.startedAt() != null) ? TIME.format(run.startedAt()) : "",
				(run.startedAt() != null && run.endedAt() != null)
						? String.valueOf(Duration.between(run.startedAt(), run.endedAt()).toSeconds()) : "",
				String.valueOf(run.written()), String.valueOf(run.skipped()), details);
	}

	record JobRun(long id, String job, String status, Map<String, String> parameters, Instant startedAt,
			Instant endedAt, long written, long skipped, String problem) {
	}

}
