package com.terrawatch.jobs;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * After a crash, the database still says that a job is running, and Spring Batch refuses
 * to restart it. This marks such jobs as failed. Jobs that another copy of this service
 * is working on are left alone, see {@link JobLocks}.
 */
@Component
class JobRecovery {

	private static final Logger log = LoggerFactory.getLogger(JobRecovery.class);

	/** A new run has no lock for a moment, or for longer while it waits for a free thread. */
	private static final Duration TIME_TO_START = Duration.ofMinutes(1);

	private final JobRepository repository;

	private final JobOperator operator;

	private final JobLocks locks;

	private final Clock clock;

	private final boolean scheduled;

	JobRecovery(JobRepository repository, JobOperator operator, JobLocks locks, Clock clock,
			@Value("${terrawatch.jobs.enabled}") boolean scheduled) {
		this.repository = repository;
		this.operator = operator;
		this.locks = locks;
		this.clock = clock;
		this.scheduled = scheduled;
	}

	@Scheduled(fixedDelayString = "1m")
	void check() {
		if (this.scheduled) {
			recover();
		}
	}

	void recover() {
		LocalDateTime latest = LocalDateTime.now(this.clock).minus(TIME_TO_START);
		for (String job : this.repository.getJobNames()) {
			for (JobExecution execution : this.repository.findRunningJobExecutions(job)) {
				if (execution.getCreateTime().isBefore(latest) && this.locks.isAbandoned(execution.getId())) {
					log.warn("Run {} of {} was interrupted. It can be restarted.", execution.getId(), job);
					this.operator.recover(execution);
				}
			}
		}
	}

}
