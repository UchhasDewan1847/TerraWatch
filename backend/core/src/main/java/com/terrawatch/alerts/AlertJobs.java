package com.terrawatch.alerts;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.LongConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

/** Finds alerts whose time has come. Each is handled in its own transaction. */
@Component
class AlertJobs {

	private static final Logger log = LoggerFactory.getLogger(AlertJobs.class);

	private final AlertRepository alerts;

	private final AlertService service;

	private final Clock clock;

	AlertJobs(AlertRepository alerts, AlertService service, Clock clock) {
		this.alerts = alerts;
		this.service = service;
		this.clock = clock;
	}

	void run() {
		Instant now = this.clock.instant();
		forEach(this.alerts.findIdsToClose(now), this.service::closeIfEnded);
		forEach(this.alerts.findIdsToEscalate(now), this.service::escalate);
	}

	private void forEach(List<Long> ids, LongConsumer action) {
		for (long id : ids) {
			try {
				action.accept(id);
			}
			catch (OptimisticLockingFailureException ex) {
				log.debug("Another copy of this service handled alert {} first", id);
			}
			catch (RuntimeException ex) {
				// One broken alert must not block the others. It is tried again next time
				log.error("Could not process alert {}", id, ex);
			}
		}
	}

}
