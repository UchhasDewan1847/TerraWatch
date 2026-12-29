package com.terrawatch.identity;

import java.time.Clock;
import java.time.Duration;

import com.terrawatch.IntegrationTest;
import com.terrawatch.TestApi;
import com.terrawatch.security.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Transactional
class PlatformAdminTests {

	@Autowired
	TestApi api;

	@Autowired
	AppUserRepository users;

	@Autowired
	CompanyRepository companies;

	@Autowired
	UserService service;

	@ParameterizedTest
	@CsvSource({ "GET,/admin/jobs", "POST,/admin/jobs/1/restart", "POST,/admin/history-loads", "POST,/admin/reports",
			"GET,/admin/failed-emails", "POST,/admin/failed-emails/replay" })
	void companyAdminsCannotRunThePlatform(String method, String path) throws Exception {
		String companyAdmin = this.api.register("admin@one.test");

		this.api.call(HttpMethod.valueOf(method), path, companyAdmin, "{}").andExpect(status().isForbidden());
		this.api.call(HttpMethod.valueOf(method), path, null, "{}").andExpect(status().isUnauthorized());
	}

	@Test
	void aCompanyCannotCreateAPlatformAdmin() throws Exception {
		this.api.createUser(this.api.register("admin@one.test"), "sneaky@one.test", "PLATFORM_ADMIN")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0]").value(containsString("company roles")));
	}

	@Test
	void platformAdminsSeeNoCompanyData() throws Exception {
		this.api.createSite(this.api.register("admin@one.test"), "Secret", "UTC");
		String operator = this.api.platformAdmin();

		this.api.call(HttpMethod.GET, "/sites", operator, null).andExpect(jsonPath("$", empty()));
		this.api.call(HttpMethod.GET, "/alerts", operator, null).andExpect(jsonPath("$.content", empty()));
		this.api.call(HttpMethod.GET, "/users", operator, null).andExpect(status().isForbidden());
		this.api.call(HttpMethod.GET, "/imports", operator, null).andExpect(status().isForbidden());
	}

	@Test
	void theFirstPlatformAdminComesFromTheSettings() {
		setup("Boss@platform.test", "long-enough-password").run(null);
		setup("boss@platform.test", "long-enough-password").run(null); // a second start changes nothing

		assertThat(this.users.findByEmail("boss@platform.test").orElseThrow().getRole())
			.isEqualTo(Role.PLATFORM_ADMIN);
	}

	private PlatformAdminSetup setup(String email, String password) {
		var properties = new AuthProperties("", Duration.ofMinutes(1), Duration.ofDays(1), true, 5, 100,
				new AuthProperties.PlatformAdmin(email, password));
		return new PlatformAdminSetup(properties, this.users, this.companies, this.service, Clock.systemUTC());
	}

}
