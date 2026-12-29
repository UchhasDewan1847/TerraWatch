package com.terrawatch.hazards;

import java.time.Instant;

record EarthquakeResponse(Long id, Double magnitude, String place, Double depthKm, double latitude, double longitude,
		Instant occurredAt) {

	static EarthquakeResponse from(Earthquake quake) {
		return new EarthquakeResponse(quake.getId(), quake.getMagnitude(), quake.getPlace(), quake.getDepthKm(),
				quake.getLatitude(), quake.getLongitude(), quake.getOccurredAt());
	}

}
