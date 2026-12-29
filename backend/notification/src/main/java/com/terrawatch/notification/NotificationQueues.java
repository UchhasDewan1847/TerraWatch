package com.terrawatch.notification;

import com.terrawatch.messages.Events;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class NotificationQueues {

	static final String EMAIL = "notification.email";

	/** Emails that kept failing wait here for a person to look at. */
	static final String EMAIL_FAILED = "notification.email.failed";

	@Bean
	Queue emailQueue() {
		return QueueBuilder.durable(EMAIL).deadLetterExchange("").deadLetterRoutingKey(EMAIL_FAILED).build();
	}

	@Bean
	Queue failedEmailQueue() {
		return QueueBuilder.durable(EMAIL_FAILED).build();
	}

	@Bean
	Binding emailBinding(Queue emailQueue, TopicExchange eventsExchange) {
		return BindingBuilder.bind(emailQueue).to(eventsExchange).with(Events.ALERT_NOTIFICATION);
	}

}
