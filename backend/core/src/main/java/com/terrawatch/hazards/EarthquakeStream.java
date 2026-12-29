package com.terrawatch.hazards;

import java.time.Duration;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.admin.NewTopic;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.transaction.TransactionException;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * The Kafka topic with earthquakes. Kafka keeps every message for a week, and each reader
 * remembers its own position. Readers therefore cannot disturb each other, and a reader
 * can go back and read everything again.
 */
@Configuration
class EarthquakeStream {

	static final String TOPIC = "earthquakes";

	/** Messages that no retry can help wait here for a person. */
	static final String FAILED_TOPIC = "earthquakes-dlt";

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

	@Bean
	NewTopic failedEarthquakesTopic() {
		return TopicBuilder.name(FAILED_TOPIC).partitions(PARTITIONS).replicas(1).build();
	}

	/**
	 * A database that is down will come back, so the reader waits for it, however long it
	 * takes. A broken message will never improve, so it is set aside at once.
	 */
	@Bean
	DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka, MeterRegistry metrics) {
		ExponentialBackOff wait = new ExponentialBackOff(1000, 2);
		wait.setMaxInterval(30_000);
		DeadLetterPublishingRecoverer setAside = new DeadLetterPublishingRecoverer(kafka);
		Counter failed = metrics.counter("terrawatch.earthquakes.failed");
		DefaultErrorHandler handler = new DefaultErrorHandler((message, problem) -> {
			setAside.accept(message, problem);
			failed.increment();
		}, wait);
		handler.defaultFalse();
		handler.addRetryableExceptions(TransientDataAccessException.class, DataAccessResourceFailureException.class,
				TransactionException.class);
		return handler;
	}

}
