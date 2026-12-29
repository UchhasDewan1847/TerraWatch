package com.terrawatch.hazards;

import java.time.Instant;

import tools.jackson.databind.JsonNode;

/**
 * Reads what we need from an earthquake as USGS sent it, in GeoJSON. The ingestion
 * service passes it on unchanged, so it does not have to know what others need.
 */
final class UsgsMessage {

	private UsgsMessage() {
	}

	/** @throws UnreadableMessageException if a required part is missing */
	static EarthquakeReport toReport(JsonNode json) {
		String id = json.path("id").asString("");
		JsonNode properties = json.path("properties");
		// GeoJSON order is longitude, latitude, depth
		JsonNode point = json.path("geometry").path("coordinates");
		if (id.isEmpty() || !properties.path("updated").isNumber() || !properties.path("time").isNumber()
				|| !point.path(0).isNumber() || !point.path(1).isNumber()) {
			throw new UnreadableMessageException("Earthquake '" + id + "' has no update time, place or time");
		}
		JsonNode place = properties.path("place");
		return new EarthquakeReport(id, number(properties.path("mag")), place.isString() ? place.asString() : null,
				number(point.path(2)), point.path(1).asDouble(), point.path(0).asDouble(),
				Instant.ofEpochMilli(properties.path("time").asLong()),
				Instant.ofEpochMilli(properties.path("updated").asLong()));
	}

	private static Double number(JsonNode value) {
		return value.isNumber() ? value.asDouble() : null;
	}

	static class UnreadableMessageException extends RuntimeException {

		UnreadableMessageException(String message) {
			super(message);
		}

	}

}
