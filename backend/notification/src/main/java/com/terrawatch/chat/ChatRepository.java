package com.terrawatch.chat;

import java.util.List;

import org.bson.types.ObjectId;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;

@Repository
class ChatRepository {

	private final MongoTemplate mongo;

	private volatile boolean indexesReady;

	ChatRepository(MongoTemplate mongo) {
		this.mongo = mongo;
	}

	/** @return the stored message, and whether it is new */
	Saved save(ChatMessage message) {
		createIndexes();
		try {
			return new Saved(this.mongo.insert(message), true);
		}
		catch (DuplicateKeyException ex) {
			ChatMessage first = this.mongo.findOne(Query.query(where("alertId").is(message.alertId())
				.and("userId")
				.is(message.userId())
				.and("clientId")
				.is(message.clientId())), ChatMessage.class);
			return new Saved(first, false);
		}
	}

	/** Returns the newest messages before the given one, oldest first. */
	List<ChatMessage> findBefore(long alertId, ObjectId before, int limit) {
		var criteria = where("alertId").is(alertId);
		if (before != null) {
			// Continues from a known message instead of skipping pages. That stays fast,
			// and new messages do not shift the pages.
			criteria = criteria.and("_id").lt(before);
		}
		return this.mongo.find(Query.query(criteria).with(Sort.by(Sort.Direction.DESC, "_id")).limit(limit),
				ChatMessage.class)
			.reversed();
	}

	/** On first use and not at startup, so the application can start without MongoDB. */
	private void createIndexes() {
		if (!this.indexesReady) {
			var indexes = this.mongo.indexOps(ChatMessage.class);
			indexes.createIndex(new Index().on("alertId", Sort.Direction.ASC).on("_id", Sort.Direction.ASC));
			indexes.createIndex(new Index().on("alertId", Sort.Direction.ASC)
				.on("userId", Sort.Direction.ASC)
				.on("clientId", Sort.Direction.ASC)
				.unique());
			this.indexesReady = true;
		}
	}

	record Saved(ChatMessage message, boolean added) {
	}

}
