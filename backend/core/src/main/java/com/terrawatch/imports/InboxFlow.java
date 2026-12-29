package com.terrawatch.imports;

import java.io.File;
import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.dsl.Pollers;
import org.springframework.integration.file.dsl.Files;
import org.springframework.integration.file.filters.ChainFileListFilter;
import org.springframework.integration.file.filters.LastModifiedFileListFilter;
import org.springframework.integration.file.filters.RegexPatternFileListFilter;
import org.springframework.integration.file.support.FileExistsMode;
import org.springframework.messaging.Message;

/**
 * Watches the drop folder: new file, start the import, move the file to "done" or
 * "rejected". Older systems often can only write files, not call an API.
 */
@Configuration
@ConditionalOnBooleanProperty("terrawatch.inbox.enabled")
class InboxFlow {

	private static final String TARGET = "targetFolder";

	@Bean
	IntegrationFlow inboxFiles(Inbox inbox, InboxProperties properties) {
		ChainFileListFilter<File> readyCsvFiles = new ChainFileListFilter<>();
		readyCsvFiles.addFilter(new RegexPatternFileListFilter("(?i)[^.].*\\.csv"));
		readyCsvFiles.addFilter(new LastModifiedFileListFilter(properties.settleTime().toSeconds()));
		return IntegrationFlow
			.from(Files.inboundAdapter(inbox.newFiles()).recursive(true).filter(readyCsvFiles),
					(source) -> source
						.poller(Pollers.fixedDelay(Duration.ofSeconds(1)).maxMessagesPerPoll(10)))
			.enrichHeaders((headers) -> headers.<File>headerFunction(TARGET, (file) -> inbox.accept(file.getPayload())))
			.handle(Files.outboundAdapter((Message<File> file) -> file.getHeaders().get(TARGET))
				.deleteSourceFiles(true)
				.fileExistsMode(FileExistsMode.REPLACE))
			.get();
	}

}
