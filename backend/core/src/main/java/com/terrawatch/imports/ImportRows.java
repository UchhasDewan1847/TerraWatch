package com.terrawatch.imports;

import java.util.List;

import com.terrawatch.imports.ImportJob.RowHandlers;

import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.listener.SkipListener;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Checks and saves the rows of one import. */
@Component
@StepScope
class ImportRows implements SkipListener<CsvLine, Object> {

	private final ImportRepository imports;

	private final DataImport source;

	private final CsvFile file;

	private final RowHandler<Object> handler;

	@SuppressWarnings("unchecked") // the same handler checks the rows and saves them
	ImportRows(ImportRepository imports, RowHandlers handlers,
			@Value("#{jobParameters['importId']}") long importId) {
		this.imports = imports;
		this.source = imports.get(importId);
		this.file = imports.content(importId);
		this.handler = (RowHandler<Object>) handlers.get(this.source.type());
	}

	Object check(CsvLine line) {
		if (line.text().isBlank()) {
			return null; // leaves the line out
		}
		return this.handler.check(this.source, this.file.parse(line.text()));
	}

	void write(Chunk<? extends Object> chunk) {
		int added = this.handler.addNew(this.source, List.copyOf(chunk.getItems()));
		this.imports.count(this.source.id(), added, chunk.size() - added);
	}

	@Override
	public void onSkipInProcess(CsvLine line, Throwable problem) {
		this.imports.addError(this.source.id(), line.number(), problem.getMessage());
	}

}
