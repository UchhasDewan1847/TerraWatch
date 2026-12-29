package com.terrawatch.notification;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.GetResponse;
import com.terrawatch.messages.AlertNotification;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/** Gives emails that kept failing another chance, once their cause is solved. */
@Component
class FailedEmails {

	private static final long CONFIRM_TIMEOUT_MS = 5000;

	private final RabbitTemplate rabbit;

	private final JsonMapper json;

	private final Clock clock;

	FailedEmails(RabbitTemplate rabbit, JsonMapper json, Clock clock) {
		this.rabbit = rabbit;
		this.json = json;
		this.clock = clock;
	}

	long count() {
		return this.rabbit.execute((channel) -> channel.messageCount(NotificationQueues.EMAIL_FAILED));
	}

	/**
	 * Moves the waiting messages back to the normal queue. A warning about heat that is
	 * already over would only confuse people, so it is dropped.
	 */
	Replay replay() {
		return this.rabbit.execute((channel) -> {
			channel.confirmSelect();
			int replayed = 0;
			int expired = 0;
			// Counted first, so a message that fails again at once is not picked up twice
			for (long left = channel.messageCount(NotificationQueues.EMAIL_FAILED); left > 0; left--) {
				GetResponse message = channel.basicGet(NotificationQueues.EMAIL_FAILED, false);
				if (message == null) {
					break;
				}
				if (isExpired(message.getBody())) {
					expired++;
				}
				else {
					channel.basicPublish("", NotificationQueues.EMAIL, withoutHistory(message.getProps()),
							message.getBody());
					channel.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
					replayed++;
				}
				// Removed only now: a crash before this line repeats a message, never loses one
				channel.basicAck(message.getEnvelope().getDeliveryTag(), false);
			}
			return new Replay(replayed, expired);
		});
	}

	private boolean isExpired(byte[] body) {
		try {
			return this.json.readValue(body, AlertNotification.class).endsAt().isBefore(this.clock.instant());
		}
		catch (JacksonException ex) {
			return false; // unreadable messages stay visible, because they fail again
		}
	}

	/** Removes what RabbitMQ and Spring wrote down about earlier failures. */
	private static AMQP.BasicProperties withoutHistory(AMQP.BasicProperties properties) {
		Map<String, Object> headers = new HashMap<>(
				(properties.getHeaders() != null) ? properties.getHeaders() : Map.of());
		headers.keySet().removeIf((name) -> name.startsWith("x-"));
		return properties.builder().headers(headers).build();
	}

	record Replay(int replayed, int expired) {
	}

}
