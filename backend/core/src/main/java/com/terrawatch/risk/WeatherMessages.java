package com.terrawatch.risk;

import java.time.Duration;
import java.util.List;

import com.terrawatch.messages.Events;
import com.terrawatch.messages.SitePlace;
import com.terrawatch.messages.WeatherReceived;
import com.terrawatch.messages.WeatherWanted;
import com.terrawatch.outbox.Outbox;
import com.terrawatch.sites.SiteDirectory;
import com.terrawatch.sites.SiteSaved;
import com.terrawatch.sites.SitesImported;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Forecasts come from the ingestion service, as messages. */
@Component
class WeatherMessages {

	static final String QUEUE = "core.weather";

	private final RiskService risks;

	private final SiteDirectory sites;

	private final Outbox outbox;

	WeatherMessages(RiskService risks, SiteDirectory sites, Outbox outbox) {
		this.risks = risks;
		this.sites = sites;
		this.outbox = outbox;
	}

	@RabbitListener(queues = QUEUE)
	void receive(WeatherReceived weather) {
		this.risks.record(weather.siteId(), weather.hours());
	}

	/** A new or changed site should not wait for the next regular forecast. */
	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	void onSiteSaved(SiteSaved event) {
		ask(List.of(event.siteId()));
	}

	/** An import adds many sites at once, so their forecasts share one message. */
	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	void onSitesImported(SitesImported event) {
		ask(event.siteIds());
	}

	private void ask(List<Long> siteIds) {
		List<SitePlace> places = siteIds.stream()
			.flatMap((id) -> this.sites.find(id).stream())
			.map((site) -> new SitePlace(site.id(), site.latitude(), site.longitude()))
			.toList();
		if (!places.isEmpty()) {
			this.outbox.add(Events.WEATHER_WANTED, new WeatherWanted(places));
		}
	}

	@Configuration
	static class Queues {

		/** After a long outage, an old forecast could still raise an alert. */
		private static final Duration USEFUL_FOR = Duration.ofHours(1);

		@Bean
		Queue weatherQueue() {
			return QueueBuilder.durable(QUEUE).ttl((int) USEFUL_FOR.toMillis()).build();
		}

		@Bean
		Binding weatherBinding(Queue weatherQueue, TopicExchange eventsExchange) {
			return BindingBuilder.bind(weatherQueue).to(eventsExchange).with(Events.WEATHER_RECEIVED);
		}

	}

}
