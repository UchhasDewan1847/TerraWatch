package com.terrawatch.risk;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import com.terrawatch.messages.WeatherHour;
import com.terrawatch.sites.SiteDirectory;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiskService {

	private static final Duration OUTLOOK = Duration.ofHours(24);

	private static final Duration LOOK_AHEAD = Duration.ofHours(48);

	private final RiskForecastRepository forecasts;

	private final SiteDirectory sites;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	RiskService(RiskForecastRepository forecasts, SiteDirectory sites, ApplicationEventPublisher events, Clock clock) {
		this.forecasts = forecasts;
		this.sites = sites;
		this.events = events;
		this.clock = clock;
	}

	/** Saves a new forecast for a site and tells other modules what it means. */
	@Transactional
	@CacheEvict(cacheNames = CacheConfig.OUTLOOK, key = "#siteId")
	public void record(long siteId, List<WeatherHour> weather) {
		this.sites.find(siteId).ifPresent((site) -> {
			this.forecasts.saveAll(siteId, weather.stream().map(HourlyRisk::from).toList(), this.clock.instant());
			List<RiskPeriod> periods = RiskPeriod.find(findUpcoming(siteId, LOOK_AHEAD), site.alertLevel());
			this.events.publishEvent(new HeatRiskUpdated(site, periods));
		});
	}

	/** Asked for by every open Sites page, but it only changes when a forecast arrives. */
	@Transactional(readOnly = true)
	@Cacheable(cacheNames = CacheConfig.OUTLOOK, key = "#siteId")
	public List<HourlyRisk> findOutlook(long siteId) {
		return findUpcoming(siteId, OUTLOOK);
	}

	/** Every asked site is in the answer, with an empty list if it has no forecast yet. */
	@Transactional(readOnly = true)
	public Map<Long, List<HourlyRisk>> findOutlooks(List<Long> siteIds) {
		Instant thisHour = this.clock.instant().truncatedTo(ChronoUnit.HOURS);
		return this.forecasts.findBetween(siteIds, thisHour, thisHour.plus(OUTLOOK));
	}

	@Transactional(readOnly = true)
	List<HourlyRisk> findUpcoming(long siteId, Duration length) {
		Instant thisHour = this.clock.instant().truncatedTo(ChronoUnit.HOURS);
		return this.forecasts.findBetween(siteId, thisHour, thisHour.plus(length));
	}

}
