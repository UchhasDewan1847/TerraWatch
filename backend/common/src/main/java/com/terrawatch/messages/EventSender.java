package com.terrawatch.messages;

import java.util.List;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/**
 * Sends messages directly and fails if RabbitMQ does not confirm them. A change in the
 * database that must not lose its message belongs in the outbox of the core service.
 */
@Service
public class EventSender {

	private static final long CONFIRM_TIMEOUT_MS = 5000;

	private final RabbitTemplate rabbit;

	EventSender(RabbitTemplate rabbit) {
		this.rabbit = rabbit;
	}

	public void send(String type, List<?> payloads) {
		this.rabbit.invoke((channel) -> {
			payloads.forEach((payload) -> channel.convertAndSend(Events.EXCHANGE, type, payload));
			channel.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
			return null;
		});
	}

}
