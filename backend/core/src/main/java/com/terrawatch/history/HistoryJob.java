package com.terrawatch.history;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.terrawatch.jobs.FailureReason;
import com.terrawatch.risk.HourlyRisk;
import com.terrawatch.sites.SiteDirectory;
import com.terrawatch.sites.SiteInfo;

import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.batch.core.partition.Partitioner;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

/**
 * Loads past weather. Every site is a partition with its own progress, so a problem with
 * one site does not stop the others, and a restart only repeats what is missing.
 */
@Configuration
class HistoryJob {

	static final String NAME = "historyLoad";

	private static final int SITES_AT_ONCE = 2;

	@Bean
	Job historyLoad(JobRepository repository, Step loadHistory, ApplicationEventPublisher events) {
		return new JobBuilder(NAME, repository).start(loadHistory).listener(new FailureReason()).listener(new JobExecutionListener() {
			@Override
			public void afterJob(JobExecution execution) {
				Period period = period(execution.getJobParameters().getString("from"),
						execution.getJobParameters().getString("to"));
				events.publishEvent(new HistoryLoaded(period.from(), period.to()));
			}
		}).build();
	}

	@Bean
	Step loadHistory(JobRepository repository, Step loadSite, SiteDirectory sites) {
		Partitioner onePerSite = (gridSize) -> {
			Map<String, ExecutionContext> partitions = new HashMap<>();
			for (SiteInfo site : sites.findAll()) {
				ExecutionContext context = new ExecutionContext();
				context.putLong("siteId", site.id());
				partitions.put("site" + site.id(), context);
			}
			return partitions;
		};
		SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("history-");
		executor.setConcurrencyLimit(SITES_AT_ONCE);
		return new StepBuilder("loadHistory", repository).partitioner("loadSite", onePerSite)
			.step(loadSite)
			.taskExecutor(executor)
			.build();
	}

	@Bean
	Step loadSite(JobRepository repository, PlatformTransactionManager transactions, PeriodReader periodReader,
			ItemProcessor<Period, List<HourlyRisk>> weatherDownload, ItemWriter<List<HourlyRisk>> weatherWriter,
			HistoryProperties properties) {
		RetryPolicy whenServiceIsBusy = RetryPolicy.builder()
			.includes(ResourceAccessException.class, HttpServerErrorException.class,
					HttpClientErrorException.TooManyRequests.class)
			.maxRetries(4)
			.delay(properties.retryDelay())
			.multiplier(2)
			.build();
		return new StepBuilder("loadSite", repository).<Period, List<HourlyRisk>>chunk(1)
			.reader(periodReader)
			.processor(weatherDownload)
			.writer(weatherWriter)
			.transactionManager(transactions)
			.faultTolerant()
			.retryPolicy(whenServiceIsBusy)
			.build();
	}

	@Bean
	@StepScope
	PeriodReader periodReader(@Value("#{jobParameters['from']}") String from,
			@Value("#{jobParameters['to']}") String to) {
		return new PeriodReader(period(from, to));
	}

	@Bean
	@StepScope
	ItemProcessor<Period, List<HourlyRisk>> weatherDownload(@Value("#{stepExecutionContext['siteId']}") long siteId,
			SiteDirectory sites, WeatherArchive archive) {
		// Returning null leaves the item out, for example when the site was just deleted
		return (year) -> sites.find(siteId)
			.map((site) -> archive.fetch(site, year.from(), year.to()).stream().map(HourlyRisk::from).toList())
			.orElse(null);
	}

	@Bean
	@StepScope
	ItemWriter<List<HourlyRisk>> weatherWriter(@Value("#{stepExecutionContext['siteId']}") long siteId,
			WeatherHistory history) {
		return (chunk) -> chunk.forEach((hours) -> history.save(siteId, hours));
	}

	private static Period period(String from, String to) {
		return new Period(LocalDate.parse(from), LocalDate.parse(to));
	}

}
