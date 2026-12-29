package com.terrawatch.jobs;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.batch.core.step.StepExecution;

/**
 * Saves why a job failed in one line. Spring Batch stores the start of the stack trace,
 * which is often cut off before the real cause. Every job should use this listener.
 */
public class FailureReason implements JobExecutionListener {

	@Override
	public void afterJob(JobExecution execution) {
		if (execution.getStatus().isUnsuccessful()) {
			execution.getStepExecutions()
				.stream()
				.map(StepExecution::getFailureExceptions)
				.flatMap(List::stream)
				.map((failure) -> causes(failure).toList())
				// The longest chain says most. A failed partition, for example, also
				// makes its parent step fail, but without a reason.
				.max(Comparator.comparingInt(List::size))
				.ifPresent((chain) -> execution.setExitStatus(
						new ExitStatus(execution.getExitStatus().getExitCode(), firstLine(chain.getLast()))));
		}
	}

	private static Stream<Throwable> causes(Throwable failure) {
		return Stream.iterate(failure, (cause) -> cause != null, Throwable::getCause);
	}

	static String firstLine(Throwable cause) {
		return cause.toString().lines().findFirst().orElse("").strip();
	}

}
