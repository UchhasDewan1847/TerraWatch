package com.terrawatch.alerts;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.IntStream;

import com.jayway.jsonpath.JsonPath;
import com.terrawatch.messages.WeatherHour;
import com.terrawatch.risk.RiskService;
import com.terrawatch.testing.TestClock;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Sets up a company with one site and two contacts, and controls its weather. */
public class AlertScenario {

	public static final double DANGER = 38;

	public static final double EXTREME_DANGER = 45;

	private final MockMvc mvc;

	private final JdbcClient jdbc;

	private final RiskService risks;

	private final TestClock clock;

	public final String admin;

	public final String supervisor;

	public final String manager;

	public final int supervisorId;

	public final int managerId;

	public final int siteId;

	public AlertScenario(MockMvc mvc, JdbcClient jdbc, RiskService risks, TestClock clock) throws Exception {
		this.mvc = mvc;
		this.jdbc = jdbc;
		this.risks = risks;
		this.clock = clock;
		clock.reset();
		this.admin = token(call(HttpMethod.POST, "/auth/register", null, """
				{"companyName":"Co","country":"BD","fullName":"Admin","email":"admin@heat.test","password":"correct-password"}"""));
		this.supervisorId = createUser("Supervisor", "SUPERVISOR");
		this.managerId = createUser("Manager", "SAFETY_MANAGER");
		this.supervisor = login("supervisor@heat.test");
		this.manager = login("manager@heat.test");
		this.siteId = JsonPath.read(
				body(call(HttpMethod.POST, "/sites", this.admin, site(this.supervisorId, this.managerId))), "$.id");
	}

	/** Forecasts heat for some hours, counted from the current hour. */
	public void forecast(double temperature, int fromHour, int toHour) {
		Instant thisHour = this.clock.instant().truncatedTo(ChronoUnit.HOURS);
		this.risks.record(this.siteId,
				IntStream.range(0, 48)
					.mapToObj((i) -> new WeatherHour(thisHour.plus(Duration.ofHours(i)),
							(i >= fromHour && i < toHour) ? temperature : 20, 50))
					.toList());
	}

	void setContacts(int... contactIds) throws Exception {
		call(HttpMethod.PUT, "/sites/" + this.siteId, this.admin, site(contactIds));
	}

	List<String> events() {
		return this.jdbc.sql("""
				select type || coalesce(' ' || user_name, '') from alert_event e join alert a on a.id = e.alert_id
				where a.site_id = ? order by e.id
				""").param(this.siteId).query(String.class).list();
	}

	List<String> messagesTo() {
		return this.jdbc.sql("select payload from outbox_event where type = 'alert.notification' order by id")
			.query(String.class)
			.list()
			.stream()
			.map((payload) -> JsonPath.<String>read(payload, "$.recipientName"))
			.toList();
	}

	public long alertId() {
		return this.jdbc.sql("select max(id) from alert where site_id = ?")
			.param(this.siteId)
			.query(Long.class)
			.single();
	}

	public ResultActions acknowledge(String token, String level) throws Exception {
		return call(HttpMethod.POST, "/alerts/" + alertId() + "/acknowledge", token,
				"{\"level\":\"%s\"}".formatted(level));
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

	private int createUser(String name, String role) throws Exception {
		return JsonPath.read(body(call(HttpMethod.POST, "/users", this.admin, """
				{"email":"%s@heat.test","fullName":"%s","password":"correct-password","role":"%s"}"""
			.formatted(name, name, role))), "$.id");
	}

	private String login(String email) throws Exception {
		return token(call(HttpMethod.POST, "/auth/login", null,
				"{\"email\":\"%s\",\"password\":\"correct-password\"}".formatted(email)));
	}

	private static String site(int... contactIds) {
		return "{\"name\":\"Factory\",\"latitude\":24,\"longitude\":90,\"timezone\":\"Asia/Dhaka\",\"alertLevel\":\"DANGER\",\"contactIds\":%s}"
			.formatted(java.util.Arrays.toString(contactIds));
	}

	private static String token(ResultActions result) throws Exception {
		return JsonPath.read(body(result), "$.accessToken");
	}

	private static String body(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString();
	}

}
