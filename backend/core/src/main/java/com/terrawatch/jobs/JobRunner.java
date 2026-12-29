package com.terrawatch.jobs;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobExecutionException;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Starts and restarts background jobs. Never call this inside a transaction: Spring Batch
 * must save its own progress even when the work is rolled back.
 */
@Service
public class JobRunner {

	/** Makes every start unique, so the same job can run again with the same input. */
	static final String RUN = "run";

	private static final int INSTANCES_PER_JOB = 20;

	private final JobOperator operator;

	private final JobRepository repository;

	private final Map<String, Job> jobs;

	JobRunner(JobOperator operator, JobRepository repository, Map<String, Job> jobs) {
		this.operator = operator;
		this.repository = repository;
		this.jobs = jobs;
	}

	/** Starts a job that may be repeated with the same parameters. */
	public long startNew(String job, JobParameters parameters) {
		return start(job,
				new JobParametersBuilder(parameters).addString(RUN, UUID.randomUUID().toString()).toJobParameters());
	}

	/** Starts a job that may complete only once for these parameters. */
	public long start(String job, JobParameters parameters) {
		try {
			return this.operator.start(this.jobs.get(job), parameters).getId();
		}
		catch (JobExecutionException ex) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage(), ex);
		}
	}

	/** Continues a failed run after the last chunk it saved. */
	public long restart(long runId) {
		JobExecution execution = this.repository.getJobExecution(runId);
		if (execution == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Run " + runId + " not found");
		}
		JobExecution latest = this.repository.getLastJobExecution(execution.getJobInstance());
		if (latest == null || JobRun.from(latest).status() != JobRun.Status.FAILED) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a failed job can be restarted");
		}
		try {
			return this.operator.restart(latest).getId();
		}
		catch (JobExecutionException ex) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage(), ex);
		}
	}

	public Optional<JobRun> findLatest(String job, JobParameters parameters) {
		return Optional.ofNullable(this.repository.getLastJobExecution(job, parameters)).map(JobRun::from);
	}

	/** The most recent runs of all jobs, newest first. */
	List<JobRun> findRecent() {
		return this.repository.getJobNames()
			.stream()
			.flatMap((job) -> this.repository.getJobInstances(job, 0, INSTANCES_PER_JOB).stream())
			.flatMap((instance) -> this.repository.getJobExecutions(instance).stream())
			.map(JobRun::from)
			.sorted(Comparator.comparingLong(JobRun::id).reversed())
			.limit(INSTANCES_PER_JOB)
			.toList();
	}

}
