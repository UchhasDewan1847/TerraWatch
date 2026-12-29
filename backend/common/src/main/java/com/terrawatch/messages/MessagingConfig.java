package com.terrawatch.messages;

import tools.jackson.databind.json.JsonMapper;

import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class MessagingConfig {

	@Bean
	TopicExchange eventsExchange() {
		return new TopicExchange(Events.EXCHANGE);
	}

	@Bean
	FanoutExchange liveExchange() {
		return new FanoutExchange(Events.LIVE_EXCHANGE);
	}

	/** Lets listeners receive a record instead of raw bytes. */
	@Bean
	JacksonJsonMessageConverter jsonMessageConverter(JsonMapper json) {
		return new JacksonJsonMessageConverter(json);
	}

}
