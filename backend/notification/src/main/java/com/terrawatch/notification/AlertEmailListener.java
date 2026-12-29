package com.terrawatch.notification;

import com.terrawatch.messages.AlertNotification;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
class AlertEmailListener {

	private final AlertEmailSender sender;

	AlertEmailListener(AlertEmailSender sender) {
		this.sender = sender;
	}

	/** An exception here causes a retry, and finally moves the message to the failed queue. */
	@RabbitListener(queues = NotificationQueues.EMAIL)
	void receive(AlertNotification notification, @Header(AmqpHeaders.MESSAGE_ID) String messageId) {
		this.sender.send(notification, messageId);
	}

}
