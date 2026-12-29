package com.terrawatch.ingestion;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.terrawatch.messages.SitePlace;
import com.terrawatch.messages.WeatherHour;
import org.junit.jupiter.api.Test;

import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenMeteoClientTests {

	private static final String PLACE = """
			{"hourly":{"time":[3600,7200],"temperature_2m":[30.5,null],"relative_humidity_2m":[60,61]}}""";

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	private final OpenMeteoClient client = new OpenMeteoClient(this.builder,
			new WeatherProperties(true, URI.create("https://weather.test/forecast"), Duration.ofMinutes(30),
					Duration.ZERO));

	@Test
	void readsASinglePlaceAndSkipsMissingValues() {
		respondWith(PLACE);

		assertThat(this.client.fetchForecasts(List.of(site(24, 90.4))))
			.containsExactly(List.of(new WeatherHour(Instant.ofEpochSecond(3600), 30.5, 60)));
	}

	@Test
	void readsSeveralPlacesInOneRequest() {
		this.server.expect(queryParam("latitude", "24.0,37.4"))
			.andExpect(queryParam("longitude", "90.4,-6.0"))
			.andRespond(withSuccess("[" + PLACE + "," + PLACE + "]", MediaType.APPLICATION_JSON));

		assertThat(this.client.fetchForecasts(List.of(site(24, 90.4), site(37.4, -6)))).hasSize(2);
	}

	@Test
	void refusesAnIncompleteAnswer() {
		respondWith("[" + PLACE + "]");

		assertThatIllegalStateException()
			.isThrownBy(() -> this.client.fetchForecasts(List.of(site(1, 1), site(2, 2))));
	}

	private void respondWith(String body) {
		this.server.expect((request) -> {
		}).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
	}

	private static SitePlace site(double latitude, double longitude) {
		return new SitePlace(1, latitude, longitude);
	}

}
