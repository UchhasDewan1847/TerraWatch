package com.terrawatch.ingestion;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
class UsgsClient {

	private static final Logger log = LoggerFactory.getLogger(UsgsClient.class);

	private final RestClient restClient;

	private final UsgsProperties properties;

	UsgsClient(RestClient.Builder builder, UsgsProperties properties) {
		this.restClient = builder.build();
		this.properties = properties;
	}

	/** Leaves out unreadable entries, so one mistake does not block all the others. */
	List<UsgsFeature> fetchLatest() {
		JsonNode feed = this.restClient.get().uri(this.properties.url()).retrieve().body(JsonNode.class);
		if (feed == null || !feed.path("features").isArray()) {
			throw new IllegalStateException("USGS returned a response without earthquakes");
		}
		List<UsgsFeature> features = new ArrayList<>();
		for (JsonNode json : feed.path("features")) {
			try {
				features.add(UsgsFeature.of(json));
			}
			catch (UsgsFeature.UnreadableFeatureException ex) {
				log.warn("Ignored an entry from USGS: {}", ex.getMessage());
			}
		}
		return features;
	}

}
