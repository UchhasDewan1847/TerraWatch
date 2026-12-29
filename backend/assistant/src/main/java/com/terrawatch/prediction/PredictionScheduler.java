package com.terrawatch.prediction;

import java.util.concurrent.TimeUnit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnBooleanProperty("terrawatch.prediction.enabled")
class PredictionScheduler {

	private final PredictionService service;

	PredictionScheduler(PredictionService service) {
		this.service = service;
	}

	/** Usually finds nothing to do. New weather arrives once a night. */
	@Scheduled(initialDelay = 10, fixedDelay = 300, timeUnit = TimeUnit.SECONDS)
	void catchUp() {
		this.service.catchUp();
	}

}
