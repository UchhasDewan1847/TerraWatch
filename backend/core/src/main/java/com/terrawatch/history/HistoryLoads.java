package com.terrawatch.history;

import java.time.Clock;
import java.time.LocalDate;

import com.terrawatch.jobs.JobRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class HistoryLoads {

	private static final Logger log = LoggerFactory.getLogger(HistoryLoads.class);

	/** Recent values are still corrected, so the last week is loaded again every night. */
	private static final int NIGHTLY_DAYS = 7;

	private final JobRunner jobs;

	private final Clock clock;

	private final boolean scheduled;

	HistoryLoads(JobRunner jobs, Clock clock, @Value("${terrawatch.jobs.enabled}") boolean scheduled) {
		this.jobs = jobs;
		this.clock = clock;
		this.scheduled = scheduled;
	}

	long start(LocalDate from, LocalDate to) {
		return this.jobs.startNew(HistoryJob.NAME, period(from, to));
	}

	private static JobParameters period(LocalDate from, LocalDate to) {
		return new JobParametersBuilder().addString("from", from.toString())
			.addString("to", to.toString())
			.toJobParameters();
	}

	@Scheduled(cron = "0 30 1 * * *")
	void nightly() {
		if (this.scheduled) {
			loadLastWeek();
		}
	}

	/** Every copy of this service tries this at the same time, and the first one wins. */
	void loadLastWeek() {
		LocalDate today = LocalDate.now(this.clock);
		try {
			this.jobs.start(HistoryJob.NAME, period(today.minusDays(NIGHTLY_DAYS), today.minusDays(1)));
		}
		catch (ResponseStatusException | DataAccessException ex) {
			log.info("The nightly load was not started here: {}", ex.getMessage());
		}
	}

}
