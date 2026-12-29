package com.terrawatch.testing;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.terrawatch.coreapi.AlertView;
import com.terrawatch.coreapi.SiteWeather;
import com.terrawatch.coreapi.TemperatureSeries;
import com.terrawatch.messages.AlertFacts;
import com.terrawatch.messages.HeatLevel;
import com.terrawatch.messages.SitePlace;
import com.terrawatch.security.Role;
import com.terrawatch.security.ServiceSecurityProperties;
import com.terrawatch.security.TokenClaims;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Stands in for the core service, so each service can be tested alone. It uses the same
 * records as the real one, so a changed field breaks the build and not the application.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeCore {

	private static final JsonMapper JSON = new JsonMapper();

	private static final Pattern ALERT = Pattern.compile("/internal/alerts/(\\d+)");

	private static final Pattern SITE = Pattern.compile("/api/v1/sites/(\\d+)");

	private static final Pattern TEMPERATURES = Pattern.compile("/internal/system/sites/(\\d+)/temperatures");

	private RSAKey key;

	private JwtEncoder encoder;

	private final Map<Long, AlertView> alerts = new ConcurrentHashMap<>();

	private final Set<String> visible = ConcurrentHashMap.newKeySet();

	private final Map<String, String> names = new ConcurrentHashMap<>();

	public final Map<Long, TemperatureSeries> weather = new ConcurrentHashMap<>();

	public final List<SitePlace> sites = new CopyOnWriteArrayList<>();

	public final List<String> requests = new CopyOnWriteArrayList<>();

	private volatile boolean broken;

	private volatile boolean keysBroken;

	FakeCore() throws JOSEException {
		changeKey();
	}

	/** Like a restart of core without a fixed key. Tokens from now on use the new one. */
	public void changeKey() throws JOSEException {
		this.key = new RSAKeyGenerator(2048).keyIDFromThumbprint(true).generate();
		this.encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(this.key)));
	}

	public void reset() {
		this.alerts.clear();
		this.visible.clear();
		this.weather.clear();
		this.sites.clear();
		this.requests.clear();
		this.broken = false;
		this.keysBroken = false;
	}

	public void breakDown() {
		this.broken = true;
	}

	public void breakKeys() {
		this.keysBroken = true;
	}

	/** Creates a signed-in user and returns the access token. */
	public String signIn(long userId, long companyId, Role role, String name) {
		return signIn(userId, companyId, role, name, Instant.now().plusSeconds(600));
	}

	public String signIn(long userId, long companyId, Role role, String name, Instant expiresAt) {
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(TokenClaims.ISSUER)
			.subject(String.valueOf(userId))
			.issuedAt(Instant.now())
			.expiresAt(expiresAt)
			.claim(TokenClaims.COMPANY, companyId)
			.claim(TokenClaims.ROLE, role.name())
			.build();
		String token = this.encoder
			.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
			.getTokenValue();
		this.names.put(token, name);
		return token;
	}

	/** Creates or changes an alert that only these users may see. */
	public AlertFacts alert(long id, long companyId, HeatLevel level, Instant from, Instant to, boolean active,
			String... tokens) {
		AlertFacts facts = new AlertFacts(id, companyId, level, 44, from, to, "Asia/Dhaka");
		this.alerts.put(id, new AlertView(facts, active, ""));
		for (String token : tokens) {
			this.visible.add("alert " + id + " " + token);
		}
		return facts;
	}

	public void showSite(long id, String token) {
		this.visible.add("site " + id + " " + token);
	}

	@Bean(destroyMethod = "")
	HttpServer coreServer() throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/", this::answer);
		server.start();
		return server;
	}

	@Bean
	DynamicPropertyRegistrar coreProperties(HttpServer coreServer) {
		String url = "http://localhost:" + coreServer.getAddress().getPort();
		return (registry) -> {
			registry.add("terrawatch.core.url", () -> url);
			registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", () -> url + "/internal/keys");
		};
	}

	private void answer(HttpExchange exchange) throws IOException {
		String path = exchange.getRequestURI().getPath();
		if (path.equals("/internal/keys")) {
			send(exchange, this.keysBroken ? 500 : 200, new JWKSet(this.key).toPublicJWKSet().toJSONObject());
			return;
		}
		this.requests.add(path);
		Object body = this.broken ? null : find(exchange, path);
		send(exchange, this.broken ? 500 : (body != null) ? 200 : 404, (body != null) ? body : Map.of());
	}

	private Object find(HttpExchange exchange, String path) {
		String token = String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")).replace("Bearer ", "");
		boolean service = exchange.getRequestHeaders().getFirst(ServiceSecurityProperties.INTERNAL_KEY_HEADER) != null;
		Matcher alert = ALERT.matcher(path);
		if (alert.matches() && this.visible.contains("alert " + alert.group(1) + " " + token)) {
			AlertView view = this.alerts.get(Long.valueOf(alert.group(1)));
			return new AlertView(view.facts(), view.active(), this.names.get(token));
		}
		Matcher site = SITE.matcher(path);
		if (site.matches() && this.visible.contains("site " + site.group(1) + " " + token)) {
			return Map.of("id", site.group(1));
		}
		if (service && path.equals("/internal/system/sites")) {
			return this.sites;
		}
		if (service && path.equals("/internal/system/weather")) {
			return this.weather.entrySet()
				.stream()
				.map((entry) -> new SiteWeather(entry.getKey(), lastHour(entry.getValue())))
				.toList();
		}
		Matcher temperatures = TEMPERATURES.matcher(path);
		if (service && temperatures.matches()) {
			return this.weather.get(Long.valueOf(temperatures.group(1)));
		}
		return null;
	}

	private static Instant lastHour(TemperatureSeries series) {
		return (series.start() != null) ? series.start().plusSeconds(3600L * (series.values().size() - 1)) : null;
	}

	private static void send(HttpExchange exchange, int status, Object body) throws IOException {
		byte[] json = JSON.writeValueAsBytes(body);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, json.length);
		exchange.getResponseBody().write(json);
		exchange.close();
	}

}
