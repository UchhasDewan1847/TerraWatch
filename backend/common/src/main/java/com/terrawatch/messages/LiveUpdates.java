package com.terrawatch.messages;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Sends news to open browsers. A browser is connected to one copy of the notification
 * service, so everything goes through RabbitMQ to all copies.
 * <p>
 * Delivery is not guaranteed. Browsers therefore load the real data from the API whenever
 * they connect, and anything that must arrive uses the outbox instead.
 */
@Service
public class LiveUpdates {

	private static final Logger log = LoggerFactory.getLogger(LiveUpdates.class);

	private final RabbitTemplate rabbit;

	private final JsonMapper json;

	private final ObjectProvider<LiveFallback> fallback;

	LiveUpdates(RabbitTemplate rabbit, JsonMapper json, ObjectProvider<LiveFallback> fallback) {
		this.rabbit = rabbit;
		this.json = json;
		this.fallback = fallback;
	}

	/** Inside a transaction, waits for the commit, so nobody hears about undone changes. */
	public void send(String topic, Object payload) {
		LiveMessage message = new LiveMessage(topic, this.json.writeValueAsString(payload));
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			publish(message);
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				publish(message);
			}
		});
	}

	private void publish(LiveMessage message) {
		try {
			this.rabbit.convertAndSend(Events.LIVE_EXCHANGE, "", message);
		}
		catch (AmqpException ex) {
			log.warn("RabbitMQ cannot be reached, so open pages get news later: {}", ex.getMessage());
			this.fallback.ifAvailable((local) -> local.deliver(message));
		}
	}

}
