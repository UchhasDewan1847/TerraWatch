package com.terrawatch.cli;

import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Talks to the same API as the website. The CLI never touches the database, so the
 * server's permissions and audit log cannot be avoided by using it.
 */
@Component
class ServerClient {

	private final RestClient http;

	private final ServerProperties properties;

	/** Only kept in memory, so it is gone when the program ends. */
	private String token;

	ServerClient(RestClient.Builder builder, ServerProperties properties) {
		this.http = builder.baseUrl(properties.url().toString()).build();
		this.properties = properties;
	}

	void login(String email, String password) {
		Map<String, Object> session = send(HttpMethod.POST, "/auth/login",
				Map.of("email", email, "password", password), new ParameterizedTypeReference<>() {
				});
		this.token = (String) session.get("accessToken");
	}

	<T> T get(String path, ParameterizedTypeReference<T> type) {
		loginFromSettings();
		return send(HttpMethod.GET, path, null, type);
	}

	<T> T post(String path, Object body, ParameterizedTypeReference<T> type) {
		loginFromSettings();
		return send(HttpMethod.POST, path, body, type);
	}

	private void loginFromSettings() {
		if (this.token != null) {
			return;
		}
		if (!StringUtils.hasText(this.properties.email()) || !StringUtils.hasText(this.properties.password())) {
			throw new IllegalStateException(
					"Sign in first with: login <email>. In a script, set TERRAWATCH_EMAIL and TERRAWATCH_PASSWORD");
		}
		login(this.properties.email(), this.properties.password());
	}

	private <T> T send(HttpMethod method, String path, Object body, ParameterizedTypeReference<T> type) {
		try {
			RestClient.RequestBodySpec request = this.http.method(method).uri("/api/v1" + path);
			if (this.token != null) {
				request.headers((headers) -> headers.setBearerAuth(this.token));
			}
			if (body != null) {
				request.body(body);
			}
			return request.retrieve().body(type);
		}
		catch (ResourceAccessException ex) {
			throw new IllegalStateException("Cannot reach " + this.properties.url() + ". Is the server running?");
		}
		catch (RestClientResponseException ex) {
			throw new IllegalStateException(explain(ex, path));
		}
	}

	private String explain(RestClientResponseException ex, String path) {
		if (ex.getStatusCode() == HttpStatus.FORBIDDEN) {
			return "Only a platform admin can do this";
		}
		if (ex.getStatusCode() == HttpStatus.UNAUTHORIZED && !path.startsWith("/auth/")) {
			this.token = null;
			return "Your session has ended. Sign in again";
		}
		ProblemDetail problem = null;
		try {
			problem = ex.getResponseBodyAs(ProblemDetail.class);
		}
		catch (RuntimeException unreadable) {
			// Not every error has a JSON body, for example one from a proxy
		}
		return (problem != null && problem.getDetail() != null) ? problem.getDetail()
				: "The server answered with status " + ex.getStatusCode().value();
	}

}
