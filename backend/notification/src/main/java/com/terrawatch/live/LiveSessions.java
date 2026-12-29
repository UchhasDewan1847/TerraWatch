package com.terrawatch.live;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecoratorFactory;

/**
 * Closes a connection when its access token expires. Without this, someone who lost
 * access could keep listening for days. The browser reconnects with a new token.
 */
@Component
class LiveSessions implements WebSocketHandlerDecoratorFactory {

	private static final Logger log = LoggerFactory.getLogger(LiveSessions.class);

	private static final CloseStatus TOKEN_EXPIRED = new CloseStatus(4001, "Token expired");

	private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

	private final Map<String, ScheduledFuture<?>> expirations = new ConcurrentHashMap<>();

	private final TaskScheduler scheduler;

	LiveSessions(@Qualifier("taskScheduler") TaskScheduler scheduler) {
		this.scheduler = scheduler;
	}

	@Override
	public WebSocketHandler decorate(WebSocketHandler handler) {
		return new WebSocketHandlerDecorator(handler) {

			@Override
			public void afterConnectionEstablished(WebSocketSession session) throws Exception {
				LiveSessions.this.sessions.put(session.getId(), session);
				super.afterConnectionEstablished(session);
			}

			@Override
			public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
				LiveSessions.this.sessions.remove(session.getId());
				ScheduledFuture<?> expiration = LiveSessions.this.expirations.remove(session.getId());
				if (expiration != null) {
					expiration.cancel(false);
				}
				super.afterConnectionClosed(session, status);
			}

		};
	}

	void closeAt(String sessionId, Instant expiresAt) {
		this.expirations.put(sessionId, this.scheduler.schedule(() -> close(sessionId), expiresAt));
		if (!this.sessions.containsKey(sessionId)) {
			// The connection was closed in the meantime
			this.expirations.remove(sessionId).cancel(false);
		}
	}

	private void close(String sessionId) {
		WebSocketSession session = this.sessions.get(sessionId);
		if (session != null) {
			try {
				session.close(TOKEN_EXPIRED);
			}
			catch (IOException ex) {
				log.debug("Could not close live connection {}", sessionId, ex);
			}
		}
	}

}
