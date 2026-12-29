package com.terrawatch.reports;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

import com.terrawatch.history.HistoryLoaded;
import com.terrawatch.incidents.IncidentsImported;
import com.terrawatch.jobs.JobRunner;

import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/** Starts the report job, by hand or because its input has changed. */
@Service
class ReportRuns {

	private final JobRunner jobs;

	ReportRuns(JobRunner jobs) {
		this.jobs = jobs;
	}

	/**
	 * @param companyId empty means every company
	 */
	long start(YearMonth from, YearMonth to, Long companyId) {
		JobParametersBuilder parameters = new JobParametersBuilder().addString("from", from.toString())
			.addString("to", to.toString());
		if (companyId != null) {
			parameters.addLong("companyId", companyId);
		}
		return this.jobs.startNew(ReportJob.NAME, parameters.toJobParameters());
	}

	/** This also runs after the nightly load, which keeps the current month up to date. */
	@EventListener
	void onHistoryLoaded(HistoryLoaded event) {
		// One day more on each side, because a month starts earlier or later at the site
		start(YearMonth.from(event.from().minusDays(1)), YearMonth.from(event.to().plusDays(1)), null);
	}

	@EventListener
	void onIncidentsImported(IncidentsImported event) {
		start(monthOf(event.first(), -1), monthOf(event.last(), 1), event.companyId());
	}

	private static YearMonth monthOf(Instant moment, int extraDays) {
		return YearMonth.from(moment.atZone(ZoneOffset.UTC).plusDays(extraDays));
	}

}
