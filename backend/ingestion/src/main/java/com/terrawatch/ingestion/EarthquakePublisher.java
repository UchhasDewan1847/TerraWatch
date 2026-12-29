package com.terrawatch.ingestion;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Puts new and revised earthquakes on the stream. */
@Component
class EarthquakePublisher {

	private final KafkaTemplate<String, String> kafka;

	private final SeenRevisions seen;

	EarthquakePublisher(KafkaTemplate<String, String> kafka, SeenRevisions seen) {
		this.kafka = kafka;
		this.seen = seen;
	}

	/**
	 * Every download repeats a whole day, so most of it was sent before.
	 * @return how many were sent now
	 */
	int publishNew(List<UsgsFeature> features) {
		Map<UsgsFeature, CompletableFuture<?>> sent = new LinkedHashMap<>();
		for (UsgsFeature feature : this.seen.withoutSeen(features)) {
			// The key sends all revisions of one earthquake to the same partition, and
			// Kafka keeps the order inside a partition
			sent.put(feature,
					this.kafka.send(EarthquakeStream.TOPIC, feature.id(), feature.json().toString()));
		}
		List<UsgsFeature> confirmed = new ArrayList<>();
		CompletionException problem = null;
		for (Map.Entry<UsgsFeature, CompletableFuture<?>> entry : sent.entrySet()) {
			try {
				entry.getValue().join();
				confirmed.add(entry.getKey());
			}
			catch (CompletionException ex) {
				problem = ex;
			}
		}
		// Only what Kafka has confirmed. The rest is sent again after the next download
		this.seen.remember(confirmed);
		if (problem != null) {
			throw problem;
		}
		return confirmed.size();
	}

}
