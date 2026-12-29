package com.terrawatch.ingestion;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.terrawatch.FakeSources;
import com.terrawatch.IntegrationTest;
import com.terrawatch.messages.EventSender;
import com.terrawatch.messages.Events;
import com.terrawatch.messages.SitePlace;
import com.terrawatch.messages.WeatherReceived;
import com.terrawatch.messages.WeatherWanted;
import com.terrawatch.testing.FakeCore;
import com.terrawatch.testing.TestClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Import(WeatherPollerTests.Receiver.class)
class WeatherPollerTests {

	@Autowired
	WeatherPoller poller;

	@Autowired
	EventSender events;

	@Autowired
	FakeCore core;

	@Autowired
	FakeSources sources;

	@Autowired
	TestClock clock;

	@Autowired
	Receiver receiver;

	@BeforeEach
	void setUp() {
		this.core.reset();
		this.clock.advance(Duration.ofDays(1)); // so the next round is always due
		this.sources.setBroken(false);
		this.sources.requests.clear();
		this.receiver.received.clear();
	}

	@Test
	void everySiteGetsItsForecastOnceInAWhile() throws Exception {
		this.core.sites.addAll(List.of(new SitePlace(1, 24, 90), new SitePlace(2, 37, -6)));
		this.poller.poll();
		this.poller.poll(); // too early

		assertThat(List.of(this.receiver.next(), this.receiver.next())).extracting(WeatherReceived::siteId)
			.containsExactly(1L, 2L);
		assertThat(this.sources.requests).containsExactly("24.0,37.0");
	}

	@Test
	void triesAgainSoonAfterAProblem() throws Exception {
		this.core.sites.add(new SitePlace(1, 24, 90));
		this.sources.setBroken(true);
		this.poller.poll();
		assertThat(this.receiver.received).isEmpty();
		this.sources.setBroken(false);
		this.poller.poll();
		assertThat(this.receiver.next().hours()).hasSize(2);
	}

	@Test
	void waitsForCore() throws Exception {
		this.core.sites.add(new SitePlace(1, 24, 90));
		this.core.breakDown();
		this.poller.poll();
		assertThat(this.sources.requests).isEmpty();
		this.core.reset();
		this.core.sites.add(new SitePlace(1, 24, 90));
		this.poller.poll();
		assertThat(this.receiver.next().siteId()).isEqualTo(1);
	}

	@Test
	void newSitesAreServedAtOnce() throws Exception {
		this.events.send(Events.WEATHER_WANTED, List.of(new WeatherWanted(List.of(new SitePlace(7, 24, 90)))));
		assertThat(this.receiver.next().siteId()).isEqualTo(7);
	}

	/** Takes the place of the core service. */
	@TestConfiguration(proxyBeanMethods = false)
	static class Receiver {

		final BlockingQueue<WeatherReceived> received = new LinkedBlockingQueue<>();

		@RabbitListener(bindings = @QueueBinding(value = @Queue,
				exchange = @Exchange(name = Events.EXCHANGE, type = "topic"), key = Events.WEATHER_RECEIVED))
		void receive(WeatherReceived weather) {
			this.received.add(weather);
		}

		WeatherReceived next() throws InterruptedException {
			WeatherReceived weather = this.received.poll(10, TimeUnit.SECONDS);
			assertThat(weather).as("a forecast").isNotNull();
			return weather;
		}

	}

}
