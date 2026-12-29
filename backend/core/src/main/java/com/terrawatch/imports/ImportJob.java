package com.terrawatch.imports;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.terrawatch.jobs.FailureReason;
import jakarta.validation.ValidationException;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.file.FlatFileItemReader;
import org.springframework.batch.infrastructure.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Imports a CSV file in chunks. Each chunk is one transaction that saves the rows, the
 * counters and the position in the file together. After a failure, a restart therefore
 * continues exactly where the last chunk ended.
 */
@Configuration
class ImportJob {

	static final String NAME = "csvImport";

	static final String IMPORT_ID = "importId";

	static final int CHUNK_SIZE = 50;

	@Bean
	Job csvImport(JobRepository repository, Step importStep, ImportRepository imports, RowHandlers handlers) {
		return new JobBuilder(NAME, repository).start(importStep).listener(new FailureReason()).listener(new JobExecutionListener() {
			@Override
			public void afterJob(JobExecution execution) {
				if (execution.getStatus() == BatchStatus.COMPLETED) {
					DataImport source = imports.get(execution.getJobParameters().getLong(IMPORT_ID));
					imports.removeContent(source.id());
					handlers.get(source.type()).finished(source);
				}
			}
		}).build();
	}

	@Bean
	Step importStep(JobRepository repository, PlatformTransactionManager transactions,
			FlatFileItemReader<CsvLine> csvReader, ImportRows rows) {
		return new StepBuilder("importStep", repository).<CsvLine, Object>chunk(CHUNK_SIZE)
			.reader(csvReader)
			.processor(rows::check)
			.writer(rows::write)
			.transactionManager(transactions)
			.faultTolerant()
			// Only mistakes in the file are skipped. Anything else, such as a database
			// problem, must stop the job so that no row is lost.
			.skipPolicy((problem, count) -> problem instanceof ValidationException)
			.skipListener(rows)
			.build();
	}

	/**
	 * Returns every line as it is. Lines are taken apart in the processor, because there a
	 * mistake can be reported together with its line number.
	 */
	@Bean
	@StepScope
	FlatFileItemReader<CsvLine> csvReader(@Value("#{jobParameters['importId']}") long importId,
			ImportRepository imports) {
		return new FlatFileItemReaderBuilder<CsvLine>().name("csvReader")
			.resource(new ByteArrayResource(imports.content(importId).text().getBytes(StandardCharsets.UTF_8)))
			.encoding(StandardCharsets.UTF_8.name())
			.comments(new String[0]) // otherwise lines starting with # would silently disappear
			.linesToSkip(1)
			.lineMapper((line, number) -> new CsvLine(number, line))
			.build();
	}

	@Bean
	RowHandlers rowHandlers(List<RowHandler<?>> handlers) {
		return new RowHandlers(handlers);
	}

	record RowHandlers(List<RowHandler<?>> all) {

		RowHandler<?> get(ImportType type) {
			return this.all.stream().filter((handler) -> handler.type() == type).findFirst().orElseThrow();
		}

	}

}
