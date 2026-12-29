package com.terrawatch.alerts;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnBooleanProperty("terrawatch.jobs.enabled")
class AlertScheduler {

	private final AlertJobs jobs;

	AlertScheduler(AlertJobs jobs) {
		this.jobs = jobs;
	}

	@Scheduled(fixedDelayString = "10s")
	void run() {
		this.jobs.run();
	}

}
