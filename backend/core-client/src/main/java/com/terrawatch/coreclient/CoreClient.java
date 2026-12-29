package com.terrawatch.coreclient;

import java.net.http.HttpClient;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import com.terrawatch.coreapi.AlertView;
import com.terrawatch.coreapi.SiteWeather;
import com.terrawatch.coreapi.TemperatureSeries;
import com.terrawatch.messages.SitePlace;
import com.terrawatch.security.ServiceSecurityProperties;
import com.terrawatch.security.UserToken;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Asks the core service. Two kinds of questions:
 * <ul>
 * <li>for a user: we pass on their token, and core decides what they may see
 * <li>for ourselves, in background jobs: we prove with a key who we are
 * </ul>
 * The circuit breaker stops asking for a while after several failures. Callers then get
 * an answer at once instead of waiting, and core can recover in peace.
 */
@Component
public class CoreClient {

	private final RestClient rest;

	private final String internalKey;

	private final CircuitBreaker breaker;

	CoreClient(RestClient.Builder builder, CoreProperties properties, ServiceSecurityProperties security,
			CircuitBreakerRegistry breakers) {
		JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(properties.timeout())
			.build());
		requests.setReadTimeout(properties.timeout());
		this.rest = builder.baseUrl(properties.url()).requestFactory(requests).build();
		this.internalKey = security.internalKey();
		this.breaker = breakers.circuitBreaker("core");
	}

	/** Finds an alert only if this user may see it. */
	public Optional<AlertView> findAlert(UserToken user, long id) {
		return call(() -> forUser("/internal/alerts/{id}", user, id).body(AlertView.class));
	}

	/** Whether this user may see the site. */
	public boolean canSeeSite(UserToken user, long id) {
		return call(() -> forUser("/api/v1/sites/{id}", user, id).toBodilessEntity()).isPresent();
	}

	/** Every site of every company. Only for background jobs. */
	public List<SitePlace> findAllSites() {
		return call(() -> forService("/internal/system/sites").body(new ParameterizedTypeReference<List<SitePlace>>() {
		})).orElseThrow();
	}

	public List<SiteWeather> findLatestWeather() {
		return call(() -> forService("/internal/system/weather")
			.body(new ParameterizedTypeReference<List<SiteWeather>>() {
			})).orElseThrow();
	}

	/** Known temperatures from the first hour up to, but not including, the last. */
	public TemperatureSeries findTemperatures(long siteId, Instant from, Instant to) {
		return call(() -> forService("/internal/system/sites/{id}/temperatures?from={from}&to={to}", siteId, from, to)
			.body(TemperatureSeries.class)).orElseThrow();
	}

	private RestClient.ResponseSpec forUser(String path, UserToken user, Object... values) {
		return this.rest.get().uri(path, values).headers((headers) -> headers.setBearerAuth(user.value())).retrieve();
	}

	private RestClient.ResponseSpec forService(String path, Object... values) {
		return this.rest.get()
			.uri(path, values)
			.header(ServiceSecurityProperties.INTERNAL_KEY_HEADER, this.internalKey)
			.retrieve();
	}

	/** "Not found" is a proper answer and not a failure, so the breaker must not count it. */
	private <T> Optional<T> call(Supplier<T> request) {
		try {
			return this.breaker.executeSupplier(() -> {
				try {
					return Optional.of(request.get());
				}
				catch (HttpClientErrorException.NotFound ex) {
					return Optional.empty();
				}
			});
		}
		catch (CallNotPermittedException | RestClientException ex) {
			throw new CoreUnavailableException(ex);
		}
	}

}
