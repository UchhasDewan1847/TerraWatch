package com.terrawatch.ml;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Calls the Python service. It has no database and no memory: every request contains
 * all it needs, so it can be restarted or replaced at any time.
 */
@Component
public class MlClient {

	private final RestClient rest;

	MlClient(RestClient.Builder builder, MlProperties properties) {
		// Java would first ask for HTTP/2, which the Python server does not speak
		HttpClient http = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(2))
			.build();
		JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
		requests.setReadTimeout(properties.timeout());
		this.rest = builder.baseUrl(properties.url()).requestFactory(requests).build();
	}

	/**
	 * Predicts the 24 hours after the last value.
	 * @param start the hour of the first value
	 * @param values one for each hour, {@code null} if unknown
	 * @throws NotEnoughHistoryException if the values do not allow a prediction
	 */
	public TemperaturePrediction predictTemperature(Instant start, List<Double> values) {
		return call(() -> {
			try {
				return this.rest.post()
					.uri("/temperature")
					.body(new TemperatureRequest(start, values))
					.retrieve()
					.requiredBody(TemperaturePrediction.class);
			}
			catch (HttpClientErrorException.UnprocessableContent ex) {
				throw new NotEnoughHistoryException(ex.getResponseBodyAs(Problem.class));
			}
		});
	}

	/** Turns texts into vectors. Similar meanings give similar vectors. */
	public List<float[]> embed(TextKind kind, List<String> texts) {
		return call(() -> this.rest.post()
			.uri("/embed")
			.body(new EmbedRequest(kind.name().toLowerCase(Locale.ROOT), texts))
			.retrieve()
			.requiredBody(EmbedResponse.class)
			.vectors());
	}

	private static <T> T call(Supplier<T> request) {
		try {
			return request.get();
		}
		catch (RestClientException ex) {
			throw new MlUnavailableException(ex);
		}
	}

	/** The model treats a short question differently from a text that may answer it. */
	public enum TextKind {

		QUERY, PASSAGE

	}

	public static class NotEnoughHistoryException extends RuntimeException {

		NotEnoughHistoryException(Problem problem) {
			super((problem != null) ? problem.detail().toString() : "There is not enough history");
		}

	}

	/**
	 * @param detail a text, or a list of mistakes in the request
	 */
	private record Problem(Object detail) {
	}

	private record TemperatureRequest(Instant start, List<Double> values) {
	}

	private record EmbedRequest(String kind, List<String> texts) {
	}

	private record EmbedResponse(List<float[]> vectors) {
	}

}
