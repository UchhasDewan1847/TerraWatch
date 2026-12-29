package com.terrawatch.chat;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One chat message, stored in MongoDB.
 * @param id grows over time, so it also gives the order
 * @param clientId chosen by the browser. Sending the same message again after a lost
 * answer then does not create a second one
 * @param userName as it was at that time
 */
@Document("chat_message")
record ChatMessage(@Id String id, long alertId, long userId, String clientId, String userName, String text,
		Instant sentAt) {
}
