package com.terrawatch.hazards;

import java.time.Duration;
import java.util.List;

import com.terrawatch.DatabaseCleaner;
import com.terrawatch.IntegrationTest;
import com.terrawatch.TestApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What the ingestion service sends, and what we make of it. */
@IntegrationTest
class EarthquakeStreamTests {

	@Autowired
	KafkaTemplate<String, String> kafka;

	@Autowired
	ConsumerFactory<String, String> consumers;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestApi api;

	@Autowired
	DatabaseCleaner cleaner;

	@BeforeEach
	@AfterEach
	void clean() {
		this.cleaner.clean();
	}

	@Test
	void savesNewAndRevisedEarthquakes() throws Exception {
		send("s1", quake("s1", 1000, "4.0"));
		send("s2", quake("s2", 1000, "null"));
		send("s1", quake("s1", 2000, "4.5"));
		send("s1", quake("s1", 1000, "4.0")); // late, and older than what we have

		awaitMagnitudes("s1:4.5", "s2:?");
	}

	@Test
	void brokenMessagesAreSetAsideAndDoNotBlockTheOthers() throws Exception {
		// The same key, so all three are in the same partition, one behind the other
		send("b1", "not json");
		send("b1", "{\"id\":\"b0\",\"properties\":{\"updated\":1}}");
		send("b1", quake("b1", 1000, "4.0"));

		awaitMagnitudes("b1:4");
		try (var consumer = this.consumers.createConsumer("dead-letter-test", "")) {
			consumer.subscribe(List.of(EarthquakeStream.FAILED_TOPIC));
			await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
				consumer.seekToBeginning(consumer.assignment());
				var failed = consumer.poll(Duration.ofMillis(500));
				assertThat(failed).extracting((message) -> message.value()).contains("not json");
				assertThat(failed).anyMatch((message) -> message.value().contains("b0"));
			});
		}
	}

	@Test
	void operatorCanReadTheStreamAgain() throws Exception {
		String operator = this.api.platformAdmin();
		send("p1", quake("p1", 1000, "4.0"));
		awaitMagnitudes("p1:4");
		this.jdbc.sql("delete from earthquake").update();

		this.api.call(HttpMethod.POST, "/admin/earthquakes/replay", this.api.register("a@co.test"), null)
			.andExpect(status().isForbidden());
		this.api.call(HttpMethod.POST, "/admin/earthquakes/replay", operator, null).andExpect(status().isAccepted());

		await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(magnitudes()).contains("p1:4"));
	}

	private void send(String key, String message) throws Exception {
		this.kafka.send(EarthquakeStream.TOPIC, key, message).get();
	}

	private void awaitMagnitudes(String... expected) {
		await().atMost(Duration.ofSeconds(10))
			.untilAsserted(() -> assertThat(magnitudes()).containsExactlyInAnyOrder(expected));
	}

	private List<String> magnitudes() {
		return this.jdbc.sql("select source_id || ':' || coalesce(magnitude::text, '?') from earthquake")
			.query(String.class)
			.list();
	}

	private static String quake(String id, long updated, String magnitude) {
		return """
				{"id":"%s","properties":{"mag":%s,"place":null,"time":1000,"updated":%s,"extra":"a field we do not use"},
				 "geometry":{"coordinates":[90.4,23.8,null]}}""".formatted(id, magnitude, updated);
	}

}
