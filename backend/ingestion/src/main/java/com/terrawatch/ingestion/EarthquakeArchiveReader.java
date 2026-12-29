package com.terrawatch.ingestion;

import java.time.Clock;
import java.time.Duration;
import java.util.Date;

import org.bson.Document;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Reads the same stream and keeps the original data in MongoDB. USGS sends more fields
 * than we use and can add new ones, which fits documents better than table columns.
 */
@Component
class EarthquakeArchiveReader {

	static final String COLLECTION = "earthquake_original";

	private static final Duration KEPT = Duration.ofDays(90);

	private final MongoTemplate mongo;

	private final JsonMapper json;

	private final Clock clock;

	private volatile boolean indexReady;

	EarthquakeArchiveReader(MongoTemplate mongo, JsonMapper json, Clock clock) {
		this.mongo = mongo;
		this.json = json;
		this.clock = clock;
	}

	@KafkaListener(topics = EarthquakeStream.TOPIC, groupId = "earthquake-archive")
	void read(String message) {
		createIndex();
		UsgsFeature feature = UsgsFeature.of(this.json.readTree(message));
		// The id contains the revision, so saving a repeat replaces it with itself
		this.mongo.save(new Document("_id", feature.id() + "@" + feature.updated()).append("sourceId", feature.id())
			.append("receivedAt", Date.from(this.clock.instant()))
			.append("original", Document.parse(message)), COLLECTION);
	}

	/** MongoDB deletes old documents by itself with this index. */
	private void createIndex() {
		if (!this.indexReady) {
			this.mongo.indexOps(COLLECTION).createIndex(new Index("receivedAt", Sort.Direction.ASC).expire(KEPT));
			this.indexReady = true;
		}
	}

}
