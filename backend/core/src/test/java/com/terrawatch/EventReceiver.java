package com.terrawatch;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.terrawatch.messages.Events;
import com.terrawatch.messages.LiveMessage;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import static org.awaitility.Awaitility.await;

/** Listens like the other services do, so tests see what really leaves this one. */
@Component
public class EventReceiver {

	private static final JsonMapper JSON = new JsonMapper();

	private final List<Message> events = new CopyOnWriteArrayList<>();

	private final List<LiveMessage> news = new CopyOnWriteArrayList<>();

	public void clear() {
		this.events.clear();
		this.news.clear();
	}

	public <T> T next(String type, Class<T> payload) {
		return JSON.readValue(nextMessage(type).getBody(), payload);
	}

	public Message nextMessage(String type) {
		Message found = await().atMost(Duration.ofSeconds(10))
			.until(() -> this.events.stream()
				.filter((event) -> event.getMessageProperties().getReceivedRoutingKey().equals(type))
				.findFirst()
				.orElse(null), (message) -> message != null);
		this.events.remove(found);
		return found;
	}

	/** Live news so far, as "topic payload". */
	public List<String> news() {
		return this.news.stream().map((message) -> message.topic() + " " + message.payload()).toList();
	}

	@RabbitListener(bindings = @QueueBinding(value = @Queue,
			exchange = @Exchange(name = Events.EXCHANGE, type = "topic"), key = "#"))
	void onEvent(Message event) {
		this.events.add(event);
	}

	@RabbitListener(bindings = @QueueBinding(value = @Queue,
			exchange = @Exchange(name = Events.LIVE_EXCHANGE, type = "fanout")))
	void onNews(LiveMessage message) {
		this.news.add(message);
	}

}
