package com.terrawatch.hazards;

import java.time.Instant;
import java.util.List;

import com.terrawatch.IntegrationTest;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Transactional
class EarthquakeServiceTests {

	private static final Instant T1 = Instant.parse("2026-01-01T00:00:00Z");

	private static final Instant T2 = T1.plusSeconds(60);

	@Autowired
	EarthquakeService service;

	@Autowired
	EarthquakeRepository repository;

	@Test
	void insertsNewEarthquakes() {
		assertThat(this.service.recordAll(List.of(report("a", 4.0, T1), report("b", 5.0, T1))))
			.isEqualTo(new RecordResult(2, 0, 0));
		assertThat(this.repository.count()).isEqualTo(2);
	}

	@Test
	void leavesUnchangedEarthquakesAlone() {
		this.service.recordAll(List.of(report("a", 4.0, T1)));

		assertThat(this.service.recordAll(List.of(report("a", 4.0, T1)))).isEqualTo(new RecordResult(0, 0, 1));
		assertThat(this.repository.count()).isEqualTo(1);
	}

	@Test
	void updatesRevisedEarthquakes() {
		this.service.recordAll(List.of(report("a", 4.0, T1)));

		assertThat(this.service.recordAll(List.of(report("a", 4.6, T2)))).isEqualTo(new RecordResult(0, 1, 0));
		assertThat(this.repository.findAll()).singleElement().extracting(Earthquake::getMagnitude).isEqualTo(4.6);
	}

	@Test
	void ignoresOlderRevisions() {
		this.service.recordAll(List.of(report("a", 4.6, T2)));

		assertThat(this.service.recordAll(List.of(report("a", 4.0, T1)))).isEqualTo(new RecordResult(0, 0, 1));
		assertThat(this.repository.findAll()).singleElement().extracting(Earthquake::getMagnitude).isEqualTo(4.6);
	}

	@Test
	void handlesTheSameEarthquakeTwiceInOneList() {
		assertThat(this.service.recordAll(List.of(report("a", 4.0, T1), report("a", 4.6, T2))))
			.isEqualTo(new RecordResult(1, 1, 0));
		assertThat(this.repository.findAll()).singleElement().extracting(Earthquake::getMagnitude).isEqualTo(4.6);
	}

	private static EarthquakeReport report(String sourceId, double magnitude, Instant updatedAt) {
		return new EarthquakeReport(sourceId, magnitude, "Test place", 10.0, 23.8, 90.4, T1, updatedAt);
	}

}
