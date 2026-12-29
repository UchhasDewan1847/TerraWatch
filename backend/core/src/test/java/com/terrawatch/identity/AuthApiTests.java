package com.terrawatch.identity;

import java.time.Instant;

import com.jayway.jsonpath.JsonPath;
import com.terrawatch.IntegrationTest;
import com.terrawatch.security.TokenClaims;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Transactional
class AuthApiTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	AppUserRepository users;

	@Autowired
	JwtEncoder encoder;

	@Test
	void registeringCreatesACompanyAdminWhoIsSignedIn() throws Exception {
		MockHttpServletResponse response = register("Rahim@Example.com").andExpect(status().isCreated())
			.andExpect(jsonPath("$.user.role").value("COMPANY_ADMIN"))
			.andExpect(jsonPath("$.user.email").value("rahim@example.com"))
			.andExpect(jsonPath("$.refreshToken").doesNotExist())
			.andReturn()
			.getResponse();

		this.mvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, bearer(response)))
			.andExpect(status().isOk());
		assertThat(this.users.findByEmail("rahim@example.com").orElseThrow().getPasswordHash())
			.startsWith("{bcrypt}");
	}

	@Test
	void refreshCookieIsProtected() throws Exception {
		assertThat(register("a@example.com").andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE))
			.contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth");
	}

	@Test
	void emailCanOnlyBeUsedOnce() throws Exception {
		register("a@example.com");

		register("A@example.com").andExpect(status().isConflict());
	}

	@Test
	void loginIgnoresEmailCase() throws Exception {
		register("a@example.com");

		login("A@Example.com", "correct-password").andExpect(status().isOk());
	}

	@Test
	void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
		register("a@example.com");

		String wrong = login("a@example.com", "wrong-password").andExpect(status().isUnauthorized())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String unknown = login("b@example.com", "wrong-password").andExpect(status().isUnauthorized())
			.andReturn()
			.getResponse()
			.getContentAsString();

		assertThat(wrong).isEqualTo(unknown).contains("Wrong email or password");
	}

	@Test
	void guessingAPasswordIsStopped() throws Exception {
		register("target@example.com");
		register("neighbour@example.com");
		for (int i = 0; i < 5; i++) {
			login("target@example.com", "guess-" + i).andExpect(status().isUnauthorized());
		}

		login("TARGET@example.com", "correct-password").andExpect(status().isTooManyRequests())
			.andExpect(header().exists(HttpHeaders.RETRY_AFTER))
			.andExpect(jsonPath("$.detail").value("Too many attempts. Try again in 15 minutes"));
		login("neighbour@example.com", "correct-password").andExpect(status().isOk());
	}

	@Test
	void signingInForgetsEarlierMistakes() throws Exception {
		register("clumsy@example.com");
		for (int i = 0; i < 8; i++) {
			login("clumsy@example.com", "typo").andExpect(status().isUnauthorized());
			login("clumsy@example.com", "correct-password").andExpect(status().isOk());
		}
	}

	@Test
	void refreshTokenWorksOnlyOnce() throws Exception {
		Cookie first = register("a@example.com").andReturn().getResponse().getCookie(AuthController.REFRESH_COOKIE);

		Cookie second = refresh(first).andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getCookie(AuthController.REFRESH_COOKIE);

		refresh(first).andExpect(status().isUnauthorized());
		refresh(second).andExpect(status().isOk());
	}

	@Test
	void logoutEndsTheSession() throws Exception {
		Cookie cookie = register("a@example.com").andReturn().getResponse().getCookie(AuthController.REFRESH_COOKIE);

		this.mvc.perform(post("/api/v1/auth/logout").cookie(cookie)).andExpect(status().isNoContent());

		refresh(cookie).andExpect(status().isUnauthorized());
	}

	@Test
	void privateEndpointsNeedAValidToken() throws Exception {
		this.mvc.perform(get("/api/v1/sites")).andExpect(status().isUnauthorized());
		this.mvc.perform(get("/api/v1/sites").header(HttpHeaders.AUTHORIZATION, "Bearer nonsense"))
			.andExpect(status().isUnauthorized());
		this.mvc.perform(get("/api/v1/earthquakes")).andExpect(status().isOk());
	}

	@Test
	void expiredTokenIsRejected() throws Exception {
		Instant past = Instant.now().minusSeconds(7200);
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(TokenClaims.ISSUER)
			.subject("1")
			.issuedAt(past)
			.expiresAt(past.plusSeconds(900))
			.claim("company_id", 1)
			.claim("role", "COMPANY_ADMIN")
			.build();
		String token = this.encoder
			.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
			.getTokenValue();

		this.mvc.perform(get("/api/v1/sites").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void weakPasswordIsExplained() throws Exception {
		this.mvc
			.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"companyName":"C","country":"BD","fullName":"F","email":"a@example.com","password":"short"}"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0]").value("password: must have at least 10 characters and at most 72 bytes"));
	}

	private ResultActions register(String email) throws Exception {
		return this.mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"companyName":"Test Co","country":"BD","fullName":"Test User","email":"%s","password":"correct-password"}"""
				.formatted(email)));
	}

	private ResultActions login(String email, String password) throws Exception {
		return this.mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
	}

	private ResultActions refresh(Cookie cookie) throws Exception {
		return this.mvc.perform(post("/api/v1/auth/refresh").cookie(cookie));
	}

	private static String bearer(MockHttpServletResponse response) throws Exception {
		return "Bearer " + JsonPath.read(response.getContentAsString(), "$.accessToken");
	}

}
