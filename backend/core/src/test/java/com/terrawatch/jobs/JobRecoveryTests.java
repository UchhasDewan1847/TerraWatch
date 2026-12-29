package com.terrawatch.jobs;

import java.time.Duration;

import javax.sql.DataSource;

import com.terrawatch.DatabaseCleaner;
import com.terrawatch.IntegrationTest;
import com.terrawatch.testing.TestClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;

@IntegrationTest
class JobRecoveryTests {

	@Autowired
	JobRepository repository;

	@Autowired
	JobRecovery recovery;

	@Autowired
	JobRunner jobs;

	@Autowired
	DatabaseCleaner database;

	@Autowired
	JobLocks locks;

	@Autowired
	DataSource dataSource;

	@Autowired
	TestClock clock;

	@BeforeEach
	@AfterEach
	void clean() {
		this.database.clean();
		this.clock.reset();
	}

	@Test
	void aJobInterruptedByACrashCanBeRestarted() {
		var parameters = new JobParametersBuilder().addString("from", "2024-01").addString("to", "2024-01").toJobParameters();
		JobExecution crashed = this.repository.createJobExecution("safetyReport", parameters);
		crashed.setStatus(BatchStatus.STARTED);
		this.repository.update(crashed);
		assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> this.jobs.restart(crashed.getId()));

		this.recovery.recover();
		assertThat(status(parameters)).isEqualTo(JobRun.Status.RUNNING); // it may just be starting
		this.clock.advance(Duration.ofMinutes(2));
		this.recovery.recover();

		JobRun run = this.jobs.findLatest("safetyReport", parameters).orElseThrow();
		assertThat(run.status()).isEqualTo(JobRun.Status.FAILED);
		assertThat(run.problem()).isEqualTo("Stopped before it finished");
		assertThat(this.jobs.restart(run.id())).isGreaterThan(run.id());
		await()
			.until(() -> status(parameters) == JobRun.Status.COMPLETED);
	}

	@Test
	void aJobOfAnotherCopyIsLeftAlone() throws Exception {
		var parameters = new JobParametersBuilder().addString("from", "2024-02").addString("to", "2024-02").toJobParameters();
		JobExecution running = this.repository.createJobExecution("safetyReport", parameters);
		running.setStatus(BatchStatus.STARTED);
		this.repository.update(running);
		this.clock.advance(Duration.ofMinutes(2));

		JobLocks otherCopy = new JobLocks(this.dataSource);
		otherCopy.beforeJob(running);
		this.recovery.recover();
		assertThat(status(parameters)).isEqualTo(JobRun.Status.RUNNING);

		otherCopy.connection().abort(Runnable::run); // the other copy crashes
		await().untilAsserted(() -> {
			this.recovery.recover();
			assertThat(status(parameters)).isEqualTo(JobRun.Status.FAILED);
		});
	}

	@Test
	void everyJobHoldsItsLockWhileItRuns() {
		var parameters = new JobParametersBuilder().addString("from", "2024-03").addString("to", "2024-03").toJobParameters();
		JobExecution mine = this.repository.createJobExecution("safetyReport", parameters);
		this.locks.beforeJob(mine);
		assertThat(this.locks.isAbandoned(mine.getId())).isFalse();
		this.locks.afterJob(mine);
		assertThat(this.locks.isAbandoned(mine.getId())).isTrue();
	}

	private JobRun.Status status(JobParameters parameters) {
		return this.jobs.findLatest("safetyReport", parameters).orElseThrow().status();
	}

}
