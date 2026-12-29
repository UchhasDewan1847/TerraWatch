package com.terrawatch.ingestion;

import java.time.Duration;
import java.util.List;

import com.terrawatch.IntegrationTest;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Uses a real Kafka, MongoDB and Redis. */
@IntegrationTest
class EarthquakeStreamTests {

	@Autowired
	EarthquakePublisher publisher;

	@Autowired
	KafkaTemplate<String, String> kafka;

	@Autowired
	StringRedisTemplate redis;

	@Autowired
	MongoTemplate mongo;

	@Autowired
	JsonMapper json;

	@BeforeEach
	void clean() {
		this.mongo.remove(new Query(), EarthquakeArchiveReader.COLLECTION);
	}

	@Test
	void theOriginalIsPassedOnAndArchivedCompletely() {
		assertThat(this.publisher.publishNew(List.of(quake("s1", 1000, 4.0), quake("s2", 1000, 5.0)))).isEqualTo(2);

		awaitOriginals(2);
		assertThat(this.mongo.findAll(Document.class, EarthquakeArchiveReader.COLLECTION))
			.allMatch((saved) -> saved.toJson().contains("a field we do not use"));
	}

	@Test
	void onlyNewRevisionsAreSentAgain() {
		this.publisher.publishNew(List.of(quake("r1", 1000, 4.0), quake("r2", 1000, 5.0)));

		assertThat(this.publisher.publishNew(List.of(quake("r1", 1000, 4.0), quake("r2", 2000, 5.5)))).isEqualTo(1);

		awaitOriginals(3);
	}

	@Test
	void losingTheMemoryInRedisDoesNoHarm() {
		this.publisher.publishNew(List.of(quake("m1", 1000, 4.0)));
		this.redis.delete("terrawatch:usgs:m1");

		assertThat(this.publisher.publishNew(List.of(quake("m1", 1000, 4.0), quake("m2", 1000, 5.0)))).isEqualTo(2);

		awaitOriginals(2);
	}

	@Test
	void brokenMessagesDoNotBlockTheOthers() throws Exception {
		this.kafka.send(EarthquakeStream.TOPIC, "b1", "not json").get();
		this.publisher.publishNew(List.of(quake("b1", 1000, 4.0)));

		awaitOriginals(1);
	}

	private void awaitOriginals(int count) {
		await().atMost(Duration.ofSeconds(10))
			.until(() -> this.mongo.getCollection(EarthquakeArchiveReader.COLLECTION).countDocuments() == count);
	}

	private UsgsFeature quake(String id, long updated, double magnitude) {
		return UsgsFeature.of(this.json.readTree("""
				{"id":"%s","properties":{"mag":%s,"place":"Test","time":1000,"updated":%s,"extra":"a field we do not use"},
				 "geometry":{"coordinates":[90.4,23.8,10]}}""".formatted(id, magnitude, updated)));
	}

}
