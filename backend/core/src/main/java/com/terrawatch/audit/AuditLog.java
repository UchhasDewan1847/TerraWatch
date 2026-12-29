package com.terrawatch.audit;

import java.time.ZoneOffset;

import com.terrawatch.messages.AuditEntry;
import com.terrawatch.messages.Events;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The one audit log for all services. The others send their entries as messages. */
@Component
class AuditLog {

	static final String QUEUE = "core.audit";

	static final String FAILED = "core.audit.failed";

	private final JdbcClient jdbc;

	AuditLog(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@RabbitListener(queues = QUEUE)
	void add(AuditEntry entry) {
		this.jdbc.sql("insert into audit_log (user_id, action, target_id, created_at) values (?, ?, ?, ?)")
			.params(entry.userId(), entry.action(), entry.targetId(), entry.at().atOffset(ZoneOffset.UTC))
			.update();
	}

	@Configuration
	static class Queues {

		@Bean
		Queue auditQueue() {
			return QueueBuilder.durable(QUEUE).deadLetterExchange("").deadLetterRoutingKey(FAILED).build();
		}

		@Bean
		Queue failedAuditQueue() {
			return QueueBuilder.durable(FAILED).build();
		}

		@Bean
		Binding auditBinding(Queue auditQueue, TopicExchange eventsExchange) {
			return BindingBuilder.bind(auditQueue).to(eventsExchange).with(Events.AUDIT);
		}

	}

}
