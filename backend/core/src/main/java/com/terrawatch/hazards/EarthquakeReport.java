package com.terrawatch.hazards;

import java.time.Instant;

/**
 * An earthquake as described by an outside source. Magnitude, place and depth can be
 * missing.
 */
public record EarthquakeReport(String sourceId, Double magnitude, String place, Double depthKm, double latitude,
		double longitude, Instant occurredAt, Instant sourceUpdatedAt) {
}
