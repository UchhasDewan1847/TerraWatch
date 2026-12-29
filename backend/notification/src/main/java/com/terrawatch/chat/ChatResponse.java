package com.terrawatch.chat;

import java.time.Instant;

record ChatResponse(String id, String clientId, long userId, String userName, String text, Instant sentAt) {

	static ChatResponse from(ChatMessage message) {
		return new ChatResponse(message.id(), message.clientId(), message.userId(), message.userName(), message.text(),
				message.sentAt());
	}

}
