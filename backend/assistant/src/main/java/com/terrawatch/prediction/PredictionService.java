package com.terrawatch.prediction;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.terrawatch.coreapi.SiteWeather;
import com.terrawatch.coreapi.TemperatureSeries;
import com.terrawatch.coreclient.CoreClient;
import com.terrawatch.coreclient.CoreUnavailableException;
import com.terrawatch.ml.MlClient;
import com.terrawatch.ml.MlUnavailableException;
import com.terrawatch.ml.TemperaturePrediction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;

/**
 * Keeps a prediction for every site. This is an experiment to learn from: alerts use the
 * forecast of the weather service, which knows far more than past temperatures.
 */
@Service
class PredictionService {

	private static final Logger log = LoggerFactory.getLogger(PredictionService.class);

	private static final Duration HOUR = Duration.ofHours(1);

	/** Older years add little and make training slower. */
	private static final Duration HISTORY = Duration.ofDays(6 * 365);

	/** History that ends earlier is probably still being loaded. */
	private static final Duration FRESH = Duration.ofDays(3);

	private static final Duration SCORED = Duration.ofDays(30);

	private final PredictionRepository predictions;

	private final CoreClient core;

	private final MlClient ml;

	private final Clock clock;

	PredictionService(PredictionRepository predictions, CoreClient core, MlClient ml, Clock clock) {
		this.predictions = predictions;
		this.core = core;
		this.ml = ml;
		this.clock = clock;
	}

	/**
	 * Predicts for every site that has newer weather than its last prediction. It looks
	 * at what is missing, so it also catches up after an outage or a new history load.
	 */
	void catchUp() {
		List<SiteWeather> sites;
		try {
			sites = this.core.findLatestWeather();
		}
		catch (CoreUnavailableException ex) {
			log.warn("Predictions have to wait, because core cannot be reached");
			return;
		}
		// No other table can point to these rows, so nobody removes them for us
		this.predictions.deleteExcept(sites.stream().map(SiteWeather::siteId).toList());
		for (SiteWeather site : sites) {
			try {
				predictIfMissing(site);
			}
			catch (MlUnavailableException ex) {
				log.warn("Predictions have to wait. {}", ex.getMessage());
				return;
			}
			catch (RuntimeException ex) {
				log.error("Could not predict the temperature for site {}", site.siteId(), ex);
			}
		}
	}

	private void predictIfMissing(SiteWeather site) {
		Instant now = this.clock.instant();
		Instant last = site.lastHour();
		if (last == null || last.isBefore(now.minus(FRESH)) || this.predictions.exists(site.siteId(), last.plus(HOUR))) {
			return;
		}
		TemperatureSeries known = this.core.findTemperatures(site.siteId(), last.minus(HISTORY), last.plus(HOUR));
		try {
			TemperaturePrediction prediction = this.ml.predictTemperature(known.start(), known.values());
			this.predictions.save(site.siteId(), last.plus(HOUR), prediction, now);
			log.info("Predicted the temperature for site {}: {}", site.siteId(), prediction.score());
		}
		catch (MlClient.NotEnoughHistoryException ex) {
			this.predictions.saveProblem(site.siteId(), last.plus(HOUR), ex.getMessage(), now);
		}
	}

	PredictionResponse find(long siteId) {
		return this.predictions.findLatest(siteId)
			.map((run) -> PredictionResponse.of(run, scoreInRealLife(siteId)))
			.orElse(PredictionResponse.NONE);
	}

	/**
	 * Compares earlier predictions with what really happened. A model can become worse
	 * over time, and the test year would not show that.
	 */
	private PredictionResponse.RealScore scoreInRealLife(long siteId) {
		Instant from = this.clock.instant().minus(SCORED);
		TemperatureSeries actual = this.core.findTemperatures(siteId, from, this.clock.instant());
		int hours = 0;
		double model = 0;
		double yesterday = 0;
		for (TemperaturePrediction.Hour hour : this.predictions.findHours(siteId, from)) {
			Double real = valueAt(actual, hour.time());
			if (real != null) {
				hours++;
				model += Math.abs(real - hour.temperature());
				yesterday += Math.abs(real - hour.yesterday());
			}
		}
		return (hours == 0) ? null : new PredictionResponse.RealScore(hours, model / hours, yesterday / hours);
	}

	private static Double valueAt(TemperatureSeries series, Instant time) {
		if (series.start() == null || time.isBefore(series.start())) {
			return null;
		}
		long index = Duration.between(series.start(), time).toHours();
		return (index < series.values().size()) ? series.values().get((int) index) : null;
	}

}
