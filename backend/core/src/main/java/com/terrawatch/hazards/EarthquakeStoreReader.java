package com.terrawatch.hazards;

import java.util.List;

import tools.jackson.databind.json.JsonMapper;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.AbstractConsumerSeekAware;
import org.springframework.stereotype.Component;

/** Reads the stream and saves earthquakes in PostgreSQL, where people can search them. */
@Component
class EarthquakeStoreReader extends AbstractConsumerSeekAware {

	private final EarthquakeService earthquakes;

	private final JsonMapper json;

	EarthquakeStoreReader(EarthquakeService earthquakes, JsonMapper json) {
		this.earthquakes = earthquakes;
		this.json = json;
	}

	/** Kafka can deliver a message twice. That is harmless, because saving ignores repeats. */
	@KafkaListener(topics = EarthquakeStream.TOPIC, groupId = "earthquake-store")
	void read(String message) {
		this.earthquakes.recordAll(List.of(UsgsMessage.toReport(this.json.readTree(message))));
	}

	/** Reads everything that Kafka still has once more, for example to repair the table. */
	void replay() {
		seekToBeginning();
	}

}
