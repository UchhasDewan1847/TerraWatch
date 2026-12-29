package com.terrawatch.live;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import com.terrawatch.messages.LiveUpdates;

import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import static org.awaitility.Awaitility.await;

/** A browser with an open live connection, for tests. */
public class LiveClient implements AutoCloseable {

	private final WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());

	private final StompSession session;

	private final LiveUpdates updates;

	private final List<String> received = new CopyOnWriteArrayList<>();

	/**
	 * @param token {@code null} for a visitor
	 */
	public LiveClient(int port, String token, LiveUpdates updates) throws Exception {
		this.updates = updates;
		this.client.setMessageConverter(new StringMessageConverter());
		StompHeaders headers = new StompHeaders();
		if (token != null) {
			headers.add("Authorization", "Bearer " + token);
		}
		this.session = this.client
			.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
					new StompSessionHandlerAdapter() {
					})
			.get(5, TimeUnit.SECONDS);
	}

	/** Returns once messages really arrive, because subscribing gives no answer. */
	public LiveClient follow(String topic) {
		tryToFollow(topic);
		String probe = UUID.randomUUID().toString();
		await().atMost(Duration.ofSeconds(5)).pollInterval(Duration.ofMillis(50)).until(() -> {
			this.updates.send(topic, probe);
			return this.received.stream().anyMatch((message) -> message.contains(probe));
		});
		return this;
	}

	public void tryToFollow(String topic) {
		this.session.subscribe(topic, new StompFrameHandler() {
			@Override
			public Type getPayloadType(StompHeaders headers) {
				return String.class;
			}

			@Override
			public void handleFrame(StompHeaders headers, Object payload) {
				LiveClient.this.received.add((String) payload);
			}
		});
	}

	public void send(String destination, String body) {
		this.session.send(destination, body);
	}

	public boolean isConnected() {
		return this.session.isConnected();
	}

	/** Everything received so far, except the probes. */
	public List<String> messages() {
		return this.received.stream().filter((message) -> message.startsWith("{")).toList();
	}

	@Override
	public void close() {
		if (this.session.isConnected()) {
			this.session.disconnect();
		}
		this.client.stop();
	}

}
