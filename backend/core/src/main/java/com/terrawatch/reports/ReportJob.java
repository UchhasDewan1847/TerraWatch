package com.terrawatch.reports;

import java.time.YearMonth;
import java.util.List;

import com.terrawatch.jobs.FailureReason;
import com.terrawatch.sites.SiteDirectory;
import com.terrawatch.sites.SiteInfo;

import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.support.ListItemReader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Calculates the monthly safety reports ahead of time, so the page opens at once. */
@Configuration
class ReportJob {

	static final String NAME = "safetyReport";

	@Bean
	Job safetyReport(JobRepository repository, Step calculateReports) {
		return new JobBuilder(NAME, repository).start(calculateReports).listener(new FailureReason()).build();
	}

	@Bean
	Step calculateReports(JobRepository repository, PlatformTransactionManager transactions,
			ListItemReader<SiteInfo> reportSites, ItemProcessor<SiteInfo, SiteMonths> reportProcessor,
			ReportRepository reports) {
		return new StepBuilder("calculateReports", repository).<SiteInfo, SiteMonths>chunk(10)
			.reader(reportSites)
			.processor(reportProcessor)
			.writer((chunk) -> chunk
				.forEach((item) -> item.months().forEach((month) -> reports.save(item.site(), month))))
			.transactionManager(transactions)
			.build();
	}

	/** Always starts at the first site. That is safe, because a report can be replaced. */
	@Bean
	@StepScope
	ListItemReader<SiteInfo> reportSites(SiteDirectory sites,
			@Value("#{jobParameters['companyId']}") Long companyId) {
		return new ListItemReader<>(sites.findAll()
			.stream()
			.filter((site) -> companyId == null || site.companyId() == companyId)
			.toList());
	}

	@Bean
	@StepScope
	ItemProcessor<SiteInfo, SiteMonths> reportProcessor(ReportCalculator calculator,
			@Value("#{jobParameters['from']}") String from, @Value("#{jobParameters['to']}") String to) {
		return (site) -> new SiteMonths(site, calculator.calculate(site, YearMonth.parse(from), YearMonth.parse(to)));
	}

	record SiteMonths(SiteInfo site, List<SiteReport> months) {
	}

}
