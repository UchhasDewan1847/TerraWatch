package com.terrawatch.jobs;

import org.springframework.batch.core.job.AbstractJob;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.batch.autoconfigure.BatchTaskExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
class JobsConfig {

	/** Gives every job the listener, so nobody can forget it. */
	@Bean
	static BeanPostProcessor jobLocking(ObjectProvider<JobLocks> locks) {
		return new BeanPostProcessor() {
			@Override
			public Object postProcessAfterInitialization(Object bean, String name) {
				if (bean instanceof AbstractJob job) {
					job.registerJobExecutionListener(locks.getObject());
				}
				return bean;
			}
		};
	}

	/**
	 * Runs jobs in the background, two at a time, so a long history load does not hold up
	 * an import. Not a default candidate, because it must not replace the executor that
	 * {@code @Async} uses.
	 */
	@Bean(defaultCandidate = false)
	@BatchTaskExecutor
	ThreadPoolTaskExecutor jobExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(2);
		executor.setThreadNamePrefix("job-");
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(20);
		return executor;
	}

}
