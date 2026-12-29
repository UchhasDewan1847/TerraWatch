package com.terrawatch.ingestion;

import java.time.Duration;

import org.apache.kafka.clients.admin.NewTopic;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * The Kafka topic with earthquakes. Kafka keeps every message for a week, and each reader
 * remembers its own position. The core service reads the same topic, and neither has to
 * know about the other.
 */
@Configuration
class EarthquakeStream {

	static final String TOPIC = "earthquakes";

	private static final int PARTITIONS = 3;

	private static final Duration KEPT = Duration.ofDays(7);

	@Bean
	NewTopic earthquakesTopic() {
		return TopicBuilder.name(TOPIC)
			.partitions(PARTITIONS)
			.replicas(1)
			.config("retention.ms", String.valueOf(KEPT.toMillis()))
			.build();
	}

	/** Waits for MongoDB to come back, but sets a broken message aside at once. */
	@Bean
	DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka) {
		ExponentialBackOff wait = new ExponentialBackOff(1000, 2);
		wait.setMaxInterval(30_000);
		DefaultErrorHandler handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafka), wait);
		handler.defaultFalse();
		handler.addRetryableExceptions(TransientDataAccessException.class, DataAccessResourceFailureException.class);
		return handler;
	}

}
