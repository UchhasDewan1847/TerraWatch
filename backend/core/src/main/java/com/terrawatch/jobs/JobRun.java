package com.terrawatch.jobs;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.step.StepExecution;

/**
 * One attempt to run a job.
 * @param problem why it failed, in one line
 */
public record JobRun(long id, String job, Status status, Map<String, String> parameters, Instant startedAt,
		Instant endedAt, long written, long skipped, String problem) {

	public enum Status {

		WAITING, RUNNING, COMPLETED, FAILED

	}

	static JobRun from(JobExecution execution) {
		Map<String, String> parameters = new TreeMap<>();
		execution.getJobParameters().forEach((parameter) -> {
			if (!parameter.name().equals(JobRunner.RUN)) {
				parameters.put(parameter.name(), String.valueOf(parameter.value()));
			}
		});
		// The step that manages partitions repeats the totals of its parts
		var steps = execution.getStepExecutions();
		boolean partitioned = steps.stream().anyMatch((step) -> step.getStepName().contains(":"));
		var counted = steps.stream().filter((step) -> !partitioned || step.getStepName().contains(":")).toList();
		return new JobRun(execution.getId(), execution.getJobInstance().getJobName(), toStatus(execution.getStatus()),
				parameters, toInstant(execution.getStartTime()), toInstant(execution.getEndTime()),
				counted.stream().mapToLong(StepExecution::getWriteCount).sum(),
				counted.stream().mapToLong(StepExecution::getSkipCount).sum(), problem(execution));
	}

	private static Status toStatus(BatchStatus status) {
		return switch (status) {
			case STARTING -> Status.WAITING;
			case STARTED, STOPPING -> Status.RUNNING;
			case COMPLETED -> Status.COMPLETED;
			case FAILED, STOPPED, ABANDONED, UNKNOWN -> Status.FAILED;
		};
	}

	private static String problem(JobExecution execution) {
		if (toStatus(execution.getStatus()) != Status.FAILED) {
			return null;
		}
		String reason = execution.getExitStatus().getExitDescription();
		return reason.isBlank() ? "Stopped before it finished" : reason;
	}

	/** Spring Batch stores local times without a time zone. */
	private static Instant toInstant(LocalDateTime time) {
		return (time != null) ? time.atZone(ZoneId.systemDefault()).toInstant() : null;
	}

}
