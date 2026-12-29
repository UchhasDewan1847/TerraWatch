package com.terrawatch.sites;

import com.jayway.jsonpath.JsonPath;
import com.terrawatch.DatabaseCleaner;
import com.terrawatch.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Transactional
class SiteApiTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	DatabaseCleaner database;

	@Autowired
	JdbcClient jdbc;

	private String admin;

	private String supervisor;

	private int supervisorId;

	private int managerId;

	private String otherCompany;

	@BeforeEach
	void createTwoCompanies() throws Exception {
		this.admin = register("admin@one.test");
		this.supervisorId = createUser("supervisor@one.test", "SUPERVISOR");
		this.managerId = createUser("manager@one.test", "SAFETY_MANAGER");
		this.supervisor = login("supervisor@one.test");
		this.otherCompany = register("admin@two.test");
	}

	@Test
	void contactsKeepTheirOrderWhenSwapped() throws Exception {
		int id = createSite("Factory", this.supervisorId, this.managerId);

		call(HttpMethod.PUT, "/sites/" + id, this.admin, site("Factory", this.managerId, this.supervisorId))
			.andExpect(status().isOk());
		// Commit for real, because the unique constraint is only checked then
		TestTransaction.flagForCommit();
		TestTransaction.end();
		try {
			call(HttpMethod.GET, "/sites/" + id, this.admin, null)
				.andExpect(jsonPath("$.contacts[*].id", contains(this.managerId, this.supervisorId)));
		}
		finally {
			this.database.clean();
		}
	}

	@Test
	void companiesCannotTouchEachOthersSites() throws Exception {
		int id = createSite("Secret site");

		call(HttpMethod.GET, "/sites", this.otherCompany, null).andExpect(jsonPath("$", empty()));
		call(HttpMethod.GET, "/sites/" + id, this.otherCompany, null).andExpect(status().isNotFound());
		call(HttpMethod.PUT, "/sites/" + id, this.otherCompany, site("Stolen")).andExpect(status().isNotFound());
		call(HttpMethod.DELETE, "/sites/" + id, this.otherCompany, null).andExpect(status().isNotFound());
		call(HttpMethod.GET, "/sites/" + id, this.admin, null).andExpect(jsonPath("$.name").value("Secret site"));
	}

	@Test
	void contactsMustBelongToTheSameCompany() throws Exception {
		call(HttpMethod.POST, "/sites", this.otherCompany, site("Site", this.supervisorId))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Every contact must be a user in your company"));
	}

	@Test
	void supervisorsSeeOnlyTheirOwnSites() throws Exception {
		createSite("Mine", this.supervisorId, this.managerId);
		int notMine = createSite("Not mine", this.managerId);

		call(HttpMethod.GET, "/sites", this.supervisor, null).andExpect(jsonPath("$[*].name", contains("Mine")))
			.andExpect(jsonPath("$[0].contacts[*].id", contains(this.supervisorId, this.managerId)));
		call(HttpMethod.GET, "/sites/" + notMine, this.supervisor, null).andExpect(status().isNotFound());
	}

	@Test
	void supervisorsCannotManageAnything() throws Exception {
		int id = createSite("Mine", this.supervisorId);

		call(HttpMethod.POST, "/sites", this.supervisor, site("New")).andExpect(status().isForbidden());
		call(HttpMethod.PUT, "/sites/" + id, this.supervisor, site("Changed")).andExpect(status().isForbidden());
		call(HttpMethod.DELETE, "/sites/" + id, this.supervisor, null).andExpect(status().isForbidden());
		call(HttpMethod.GET, "/users", this.supervisor, null).andExpect(status().isForbidden());
	}

	@Test
	void onlyAdminsCreateUsers() throws Exception {
		call(HttpMethod.POST, "/users", login("manager@one.test"), user("new@one.test", "COMPANY_ADMIN"))
			.andExpect(status().isForbidden());
	}

	@Test
	void sitesCanBeDeleted() throws Exception {
		int id = createSite("Factory", this.supervisorId);

		call(HttpMethod.DELETE, "/sites/" + id, this.admin, null).andExpect(status().isNoContent());

		call(HttpMethod.GET, "/sites", this.admin, null).andExpect(jsonPath("$", empty()));
	}

	@Test
	void changesAreAuditedButRefusedOnesAreNot() throws Exception {
		int id = createSite("Factory", this.supervisorId);
		call(HttpMethod.PUT, "/sites/" + id, this.otherCompany, site("Stolen"));
		call(HttpMethod.DELETE, "/sites/" + id, this.admin, null);

		assertThat(this.jdbc.sql("select action from audit_log where target_id = ? and action like 'SITE%' order by id")
			.param(id)
			.query(String.class)
			.list()).containsExactly("SITE_CREATED", "SITE_DELETED");
		assertThat(this.jdbc.sql("select count(*) from audit_log where user_id is null and action like 'SITE%'")
			.query(Long.class)
			.single()).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{\"name\":\"S\",\"latitude\":95,\"longitude\":0,\"timezone\":\"Asia/Dhaka\",\"alertLevel\":\"DANGER\",\"contactIds\":[]}",
			"{\"name\":\"S\",\"latitude\":1,\"longitude\":0,\"timezone\":\"Mars/Base\",\"alertLevel\":\"DANGER\",\"contactIds\":[]}",
			"{\"name\":\"S\",\"latitude\":1,\"longitude\":0,\"timezone\":\"Asia/Dhaka\",\"alertLevel\":\"DANGER\",\"contactIds\":[1,1]}",
			"{\"name\":\"S\",\"latitude\":1,\"longitude\":0,\"timezone\":\"Asia/Dhaka\",\"alertLevel\":\"LOW\",\"contactIds\":[]}",
			"{\"name\":\" \",\"latitude\":1,\"longitude\":0,\"timezone\":\"Asia/Dhaka\",\"alertLevel\":\"DANGER\",\"contactIds\":[]}" })
	void invalidSitesAreRejected(String body) throws Exception {
		call(HttpMethod.POST, "/sites", this.admin, body).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.length()").value(1));
	}

	private int createSite(String name, int... contactIds) throws Exception {
		return id(call(HttpMethod.POST, "/sites", this.admin, site(name, contactIds)).andExpect(status().isCreated()));
	}

	private int createUser(String email, String role) throws Exception {
		return id(call(HttpMethod.POST, "/users", this.admin, user(email, role)).andExpect(status().isCreated()));
	}

	private String register(String email) throws Exception {
		return token(call(HttpMethod.POST, "/auth/register", null, """
				{"companyName":"Co","country":"BD","fullName":"Admin","email":"%s","password":"correct-password"}"""
			.formatted(email)));
	}

	private String login(String email) throws Exception {
		return token(call(HttpMethod.POST, "/auth/login", null,
				"{\"email\":\"%s\",\"password\":\"correct-password\"}".formatted(email)));
	}

	private ResultActions call(HttpMethod method, String path, String token, String body) throws Exception {
		var builder = request(method, "/api/v1" + path);
		if (token != null) {
			builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		}
		if (body != null) {
			builder.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return this.mvc.perform(builder);
	}

	private static String site(String name, int... contactIds) {
		return "{\"name\":\"%s\",\"latitude\":24.0,\"longitude\":90.4,\"timezone\":\"Asia/Dhaka\",\"alertLevel\":\"DANGER\",\"contactIds\":%s}"
			.formatted(name, java.util.Arrays.toString(contactIds));
	}

	private static String user(String email, String role) {
		return "{\"email\":\"%s\",\"fullName\":\"User\",\"password\":\"correct-password\",\"role\":\"%s\"}"
			.formatted(email, role);
	}

	private static int id(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private static String token(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.accessToken");
	}

}
