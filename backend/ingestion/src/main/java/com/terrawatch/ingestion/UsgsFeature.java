package com.terrawatch.ingestion;

import tools.jackson.databind.JsonNode;

/** One earthquake exactly as USGS sent it, in GeoJSON. We only read what we need here. */
record UsgsFeature(String id, long updated, JsonNode json) {

	/** @throws UnreadableFeatureException if a required part is missing */
	static UsgsFeature of(JsonNode json) {
		String id = json.path("id").asString("");
		JsonNode updated = json.path("properties").path("updated");
		if (id.isEmpty() || !updated.isNumber()) {
			throw new UnreadableFeatureException("An earthquake has no id or update time");
		}
		return new UsgsFeature(id, updated.asLong(), json);
	}

	static class UnreadableFeatureException extends RuntimeException {

		UnreadableFeatureException(String message) {
			super(message);
		}

	}

}
