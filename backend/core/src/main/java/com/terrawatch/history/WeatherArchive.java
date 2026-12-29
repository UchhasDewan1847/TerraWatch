package com.terrawatch.history;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.terrawatch.messages.WeatherHour;
import com.terrawatch.sites.SiteInfo;
import tools.jackson.databind.JsonNode;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/** Downloads past weather from Open-Meteo. */
@Component
class WeatherArchive {

	private final RestClient restClient;

	private final HistoryProperties properties;

	WeatherArchive(RestClient.Builder builder, HistoryProperties properties) {
		this.restClient = builder.build();
		this.properties = properties;
	}

	/** Both days are included. */
	List<WeatherHour> fetch(SiteInfo site, LocalDate from, LocalDate to) {
		URI uri = UriComponentsBuilder.fromUri(this.properties.url())
			.queryParam("latitude", site.latitude())
			.queryParam("longitude", site.longitude())
			.queryParam("start_date", from)
			.queryParam("end_date", to)
			.queryParam("hourly", "temperature_2m,relative_humidity_2m")
			.queryParam("timeformat", "unixtime")
			.queryParam("timezone", "GMT")
			.build()
			.toUri();
		JsonNode hourly = this.restClient.get().uri(uri).retrieve().requiredBody(JsonNode.class).path("hourly");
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

}
