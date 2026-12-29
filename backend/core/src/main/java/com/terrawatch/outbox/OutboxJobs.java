package com.terrawatch.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnBooleanProperty("terrawatch.jobs.enabled")
class OutboxJobs {

	private final OutboxRelay relay;

	OutboxJobs(OutboxRelay relay) {
		this.relay = relay;
	}

	@Scheduled(fixedDelayString = "2s")
	void publish() {
		this.relay.publishWaiting();
	}

	@Scheduled(cron = "0 30 3 * * *")
	void cleanUp() {
		this.relay.deleteOld();
	}

}
