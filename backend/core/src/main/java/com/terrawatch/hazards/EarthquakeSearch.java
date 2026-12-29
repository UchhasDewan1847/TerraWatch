package com.terrawatch.hazards;

import java.time.Instant;
import java.util.stream.Stream;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;

/** Optional search filters. A filter that is null is not applied. */
record EarthquakeSearch(Double minMagnitude, Instant from, Instant to,
		@DecimalMin("-90") @DecimalMax("90") Double latitude, @DecimalMin("-180") @DecimalMax("180") Double longitude,
		@Positive @DecimalMax("20100") Double radiusKm) {

	@AssertTrue(message = "from must be before to")
	boolean isTimeRangeValid() {
		return this.from == null || this.to == null || this.from.isBefore(this.to);
	}

	@AssertTrue(message = "latitude, longitude and radiusKm must be given together")
	boolean isAreaComplete() {
		long given = Stream.of(this.latitude, this.longitude, this.radiusKm).filter((value) -> value != null).count();
		return given == 0 || given == 3;
	}

	boolean hasArea() {
		return this.latitude != null && this.longitude != null && this.radiusKm != null;
	}

}
