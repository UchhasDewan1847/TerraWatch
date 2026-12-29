package com.terrawatch.outbox;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;

import com.terrawatch.messages.Events;
import com.terrawatch.messages.Traces;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moves waiting messages to RabbitMQ. A crash after sending but before the commit sends a
 * message twice, so receivers must ignore repeats.
 */
@Component
class OutboxRelay {

	private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

	private static final int BATCH_SIZE = 50;

	private static final long CONFIRM_TIMEOUT_MS = 5000;

	private final JdbcClient jdbc;

	private final RabbitTemplate rabbit;

	private final Clock clock;

	private final Traces traces;

	OutboxRelay(JdbcClient jdbc, RabbitTemplate rabbit, Clock clock, Traces traces) {
		this.jdbc = jdbc;
		this.rabbit = rabbit;
		this.clock = clock;
		this.traces = traces;
	}

	@Transactional
	void publishWaiting() {
		// "skip locked" lets several copies of the application share the work
		List<Waiting> waiting = this.jdbc.sql("""
				select id, type, payload, trace from outbox_event where published_at is null
				order by id limit ? for update skip locked
				""").param(BATCH_SIZE).query(Waiting.class).list();
		if (waiting.isEmpty()) {
			return;
		}
		try {
			this.rabbit.invoke((channel) -> {
				waiting.forEach((event) -> this.traces.continueFrom(event.trace(), "outbox " + event.type(),
						() -> channel.send(Events.EXCHANGE, event.type(), toMessage(event))));
				channel.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
				return null;
			});
		}
		catch (AmqpException ex) {
			log.warn("Could not reach RabbitMQ, {} messages are waiting: {}", waiting.size(), ex.getMessage());
			return;
		}
		this.jdbc.sql("update outbox_event set published_at = :now where id in (:ids)")
			.param("now", this.clock.instant().atOffset(ZoneOffset.UTC))
			.param("ids", waiting.stream().map(Waiting::id).toList())
			.update();
	}

	@Transactional
	void deleteOld() {
		this.jdbc.sql("delete from outbox_event where published_at < ?")
			.param(this.clock.instant().minus(Duration.ofDays(7)).atOffset(ZoneOffset.UTC))
			.update();
	}

	private static Message toMessage(Waiting event) {
		return MessageBuilder.withBody(event.payload().getBytes(StandardCharsets.UTF_8))
			.setContentType(MessageProperties.CONTENT_TYPE_JSON)
			.setMessageId("outbox-" + event.id())
			.build();
	}

	record Waiting(long id, String type, String payload, String trace) {
	}

}
