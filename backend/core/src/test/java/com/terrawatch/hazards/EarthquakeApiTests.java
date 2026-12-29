package com.terrawatch.hazards;

import java.time.Instant;

import com.terrawatch.IntegrationTest;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Transactional
class EarthquakeApiTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	EarthquakeRepository repository;

	@Test
	void listsNewestFirst() throws Exception {
		save("old", "2026-01-01T00:00:00Z");
		save("new", "2026-01-02T00:00:00Z");

		this.mvc.perform(get("/api/v1/earthquakes"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0].place").value("new"))
			.andExpect(jsonPath("$.content[1].place").value("old"))
			.andExpect(jsonPath("$.page.totalElements").value(2));
	}

	@Test
	void unknownIdIsNotFound() throws Exception {
		this.mvc.perform(get("/api/v1/earthquakes/999999")).andExpect(status().isNotFound());
	}

	@Test
	void rejectsOversizedPages() throws Exception {
		this.mvc.perform(get("/api/v1/earthquakes?size=101")).andExpect(status().isBadRequest());
	}

	private void save(String place, String time) {
		Instant at = Instant.parse(time);
		this.repository.saveAndFlush(new Earthquake(new EarthquakeReport(place, 4.0, place, 10.0, 23.8, 90.4, at, at)));
	}

}
