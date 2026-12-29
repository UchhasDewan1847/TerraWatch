package com.terrawatch.live;

import com.terrawatch.messages.Events;
import com.terrawatch.messages.LiveFallback;
import com.terrawatch.messages.LiveMessage;

import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/** Hands news to the browsers that are connected to this copy of the service. */
@Component
class LiveRelay implements LiveFallback {

	private final SimpMessagingTemplate browsers;

	LiveRelay(SimpMessagingTemplate browsers) {
		this.browsers = browsers;
	}

	/**
	 * Every copy has a queue of its own without a name, so each of them gets everything.
	 * The queue disappears with the copy.
	 */
	@Override
	@RabbitListener(bindings = @QueueBinding(value = @Queue,
			exchange = @Exchange(name = Events.LIVE_EXCHANGE, type = "fanout")))
	public void deliver(LiveMessage message) {
		this.browsers.convertAndSend(message.topic(), message.payload());
	}

}
