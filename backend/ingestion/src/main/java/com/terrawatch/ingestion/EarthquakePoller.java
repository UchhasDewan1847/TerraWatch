package com.terrawatch.ingestion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnBooleanProperty("terrawatch.usgs.enabled")
class EarthquakePoller {

	private static final Logger log = LoggerFactory.getLogger(EarthquakePoller.class);

	private final UsgsClient client;

	private final EarthquakePublisher publisher;

	EarthquakePoller(UsgsClient client, EarthquakePublisher publisher) {
		this.client = client;
		this.publisher = publisher;
	}

	// If a run throws, Spring logs the error and still runs the next one
	@Scheduled(fixedDelayString = "${terrawatch.usgs.poll-interval}")
	void poll() {
		int sent = this.publisher.publishNew(this.client.fetchLatest());
		if (sent > 0) {
			log.info("{} new or revised earthquakes", sent);
		}
	}

}
