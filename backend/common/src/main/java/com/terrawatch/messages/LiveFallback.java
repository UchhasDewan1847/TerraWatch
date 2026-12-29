package com.terrawatch.messages;

/** Delivers news without RabbitMQ. Only the service with the browsers can do that. */
public interface LiveFallback {

	void deliver(LiveMessage message);

}
