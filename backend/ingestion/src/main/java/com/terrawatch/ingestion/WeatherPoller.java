package com.terrawatch.ingestion;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.terrawatch.coreclient.CoreClient;
import com.terrawatch.coreclient.CoreUnavailableException;
import com.terrawatch.messages.EventSender;
import com.terrawatch.messages.Events;
import com.terrawatch.messages.SitePlace;
import com.terrawatch.messages.WeatherHour;
import com.terrawatch.messages.WeatherReceived;
import com.terrawatch.messages.WeatherWanted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Fetches forecasts for all sites and hands them to the core service as messages. */
@Component
@ConditionalOnBooleanProperty("terrawatch.weather.enabled")
class WeatherPoller {

	private static final Logger log = LoggerFactory.getLogger(WeatherPoller.class);

	private static final int SITES_PER_REQUEST = 50;

	private final OpenMeteoClient client;

	private final CoreClient core;

	private final EventSender events;

	private final WeatherProperties properties;

	private final Clock clock;

	private Instant nextPoll = Instant.MIN;

	WeatherPoller(OpenMeteoClient client, CoreClient core, EventSender events, WeatherProperties properties,
			Clock clock) {
		this.client = client;
		this.core = core;
		this.events = events;
		this.properties = properties;
		this.clock = clock;
	}

	/**
	 * Looks often, but usually has nothing to do. If something was down, it tries again
	 * soon instead of leaving everyone without a forecast for half an hour.
	 */
	@Scheduled(fixedDelayString = "${terrawatch.weather.retry-interval}")
	void poll() {
		Instant now = this.clock.instant();
		if (now.isBefore(this.nextPoll)) {
			return;
		}
		List<SitePlace> sites;
		try {
			sites = this.core.findAllSites();
		}
		catch (CoreUnavailableException ex) {
			log.warn("Core cannot tell us the sites, trying again soon"); // normal during a start
			return;
		}
		if (update(sites)) {
			this.nextPoll = now.plus(this.properties.pollInterval());
		}
	}

	/** Core asks for new and changed sites, so they do not wait for the next round. */
	@RabbitListener(bindings = @QueueBinding(value = @Queue(name = "ingestion.weather-wanted", durable = "true"),
			exchange = @Exchange(name = Events.EXCHANGE, type = "topic"), key = Events.WEATHER_WANTED))
	void onWanted(WeatherWanted wanted) {
		update(wanted.sites());
	}

	/** @return whether every site has its forecast */
	private boolean update(List<SitePlace> sites) {
		boolean complete = true;
		for (int i = 0; i < sites.size(); i += SITES_PER_REQUEST) {
			List<SitePlace> batch = sites.subList(i, Math.min(i + SITES_PER_REQUEST, sites.size()));
			try {
				List<List<WeatherHour>> forecasts = this.client.fetchForecasts(batch);
				List<WeatherReceived> messages = new ArrayList<>();
				for (int j = 0; j < batch.size(); j++) {
					messages.add(new WeatherReceived(batch.get(j).id(), forecasts.get(j)));
				}
				this.events.send(Events.WEATHER_RECEIVED, messages);
				log.info("Weather sent for {} sites", batch.size());
			}
			catch (RuntimeException ex) {
				// One failed group must not stop the others from getting their warnings
				log.error("Could not update the weather for {} sites", batch.size(), ex);
				complete = false;
			}
		}
		return complete;
	}

}
