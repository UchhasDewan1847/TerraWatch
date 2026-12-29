package com.terrawatch.hazards;

import java.time.Instant;
import java.util.List;

import com.terrawatch.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Transactional
class EarthquakeSearchTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	EarthquakeService service;

	@BeforeEach
	void saveEarthquakes() {
		this.service.recordAll(List.of(quake("Narsingdi", 5.5, 23.92, 90.72, "2026-01-01T00:00:00Z"),
				quake("Chattogram", 4.0, 22.36, 91.78, "2026-01-02T00:00:00Z"),
				quake("Fiji", 6.0, -17.7, 179.9, "2026-01-03T00:00:00Z"),
				quake("Unknown size", null, 0, 0, "2026-01-04T00:00:00Z")));
	}

	@Test
	void withoutFiltersReturnsEverythingNewestFirst() throws Exception {
		expectPlaces("", "Unknown size", "Fiji", "Chattogram", "Narsingdi");
	}

	@Test
	void filtersByMagnitude() throws Exception {
		expectPlaces("minMagnitude=5.5", "Fiji", "Narsingdi");
	}

	@Test
	void filtersByTimeIncludingStartAndExcludingEnd() throws Exception {
		expectPlaces("from=2026-01-01T00:00:00Z&to=2026-01-02T00:00:00Z", "Narsingdi");
	}

	@Test
	void filtersByDistance() throws Exception {
		// From Dhaka: Narsingdi is about 34 km away, Chattogram about 213 km
		expectPlaces("latitude=23.81&longitude=90.41&radiusKm=100", "Narsingdi");
		expectPlaces("latitude=23.81&longitude=90.41&radiusKm=200", "Narsingdi");
		expectPlaces("latitude=23.81&longitude=90.41&radiusKm=230", "Chattogram", "Narsingdi");
	}

	@Test
	void findsEarthquakesAcrossTheDateLine() throws Exception {
		expectPlaces("latitude=-17.7&longitude=-179.9&radiusKm=50", "Fiji");
	}

	@Test
	void combinesFilters() throws Exception {
		expectPlaces("minMagnitude=5&latitude=23.81&longitude=90.41&radiusKm=230", "Narsingdi");
	}

	@ParameterizedTest
	@ValueSource(strings = { "latitude=23.81", "latitude=95&longitude=0&radiusKm=10", "minMagnitude=big",
			"from=2026-01-02T00:00:00Z&to=2026-01-01T00:00:00Z", "from=yesterday", "size=101" })
	void explainsInvalidFilters(String query) throws Exception {
		this.mvc.perform(get("/api/v1/earthquakes?" + query))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors", not(empty())));
	}

	private void expectPlaces(String query, String... places) throws Exception {
		this.mvc.perform(get("/api/v1/earthquakes?" + query))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[*].place", contains(places)));
	}

	private static EarthquakeReport quake(String place, Double magnitude, double latitude, double longitude,
			String time) {
		Instant at = Instant.parse(time);
		return new EarthquakeReport(place, magnitude, place, 10.0, latitude, longitude, at, at);
	}

}
