package com.terrawatch.ingestion;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import com.terrawatch.messages.SitePlace;
import com.terrawatch.messages.WeatherHour;
import tools.jackson.databind.JsonNode;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

@Component
class OpenMeteoClient {

	private final RestClient restClient;

	private final WeatherProperties properties;

	OpenMeteoClient(RestClient.Builder builder, WeatherProperties properties) {
		this.restClient = builder.build();
		this.properties = properties;
	}

	/** Fetches the next 48 hours for several sites at once, in the same order. */
	List<List<WeatherHour>> fetchForecasts(List<SitePlace> sites) {
		URI uri = UriComponentsBuilder.fromUri(this.properties.url())
			.queryParam("latitude", join(sites, SitePlace::latitude))
			.queryParam("longitude", join(sites, SitePlace::longitude))
			.queryParam("hourly", "temperature_2m,relative_humidity_2m")
			.queryParam("forecast_hours", 48)
			.queryParam("timeformat", "unixtime")
			.queryParam("timezone", "GMT")
			.build()
			.toUri();
		JsonNode body = this.restClient.get().uri(uri).retrieve().body(JsonNode.class);
		// The service sends a list for several places, but a single object for one
		List<JsonNode> places = (body != null && body.isArray()) ? List.copyOf(body.values()) : List.of(body);
		if (places.size() != sites.size()) {
			throw new IllegalStateException("Asked for " + sites.size() + " forecasts but got " + places.size());
		}
		return places.stream().map(OpenMeteoClient::toHours).toList();
	}

	private static List<WeatherHour> toHours(JsonNode place) {
		JsonNode hourly = place.path("hourly");
		List<WeatherHour> hours = new ArrayList<>();
		for (int i = 0; i < hourly.path("time").size(); i++) {
			JsonNode temperature = hourly.path("temperature_2m").path(i);
			JsonNode humidity = hourly.path("relative_humidity_2m").path(i);
			if (temperature.isNumber() && humidity.isNumber()) {
				hours.add(new WeatherHour(Instant.ofEpochSecond(hourly.path("time").path(i).asLong()),
						temperature.asDouble(), humidity.asDouble()));
			}
		}
		return hours;
	}

	private static String join(List<SitePlace> sites, ToDoubleFunction<SitePlace> value) {
		return sites.stream().map((site) -> Double.toString(value.applyAsDouble(site))).collect(Collectors.joining(","));
	}

}
