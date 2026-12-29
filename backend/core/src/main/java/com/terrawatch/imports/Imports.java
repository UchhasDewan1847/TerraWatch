package com.terrawatch.imports;

import java.util.List;

import com.terrawatch.audit.Audited;
import com.terrawatch.imports.ImportJob.RowHandlers;
import com.terrawatch.jobs.JobRun;
import com.terrawatch.jobs.JobRunner;
import com.terrawatch.security.CurrentUser;
import jakarta.validation.ValidationException;

import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Accepts files and follows their progress. Not transactional, see {@link JobRunner}. */
@Service
class Imports {

	private static final int LATEST = 20;

	private static final int ERRORS_SHOWN = 100;

	private final ImportRepository imports;

	private final RowHandlers handlers;

	private final JobRunner jobs;

	Imports(ImportRepository imports, RowHandlers handlers, JobRunner jobs) {
		this.imports = imports;
		this.handlers = handlers;
		this.jobs = jobs;
	}

	/**
	 * Stores a file and starts importing it in the background.
	 * @param userId empty when another system delivered the file
	 * @throws ValidationException if the file as a whole cannot be used
	 */
	@Audited(action = "IMPORT_STARTED", target = "#result")
	public long start(long companyId, Long userId, ImportType type, String fileName, byte[] content) {
		CsvFile file = CsvFile.read(content);
		file.requireColumns(this.handlers.get(type).columns());
		String shortName = fileName.replaceAll("\\p{Cntrl}", " ");
		long id = this.imports.add(companyId, userId, type,
				shortName.substring(Math.max(0, shortName.length() - 200)), file);
		this.jobs.start(ImportJob.NAME, parameters(id));
		return id;
	}

	List<ImportResponse> findLatest(CurrentUser user) {
		return this.imports.findLatest(user.companyId(), LATEST).stream().map(this::toResponse).toList();
	}

	ImportResponse find(CurrentUser user, long id) {
		return toResponse(load(user, id));
	}

	List<ImportRepository.RowError> findErrors(CurrentUser user, long id) {
		return this.imports.findErrors(load(user, id).id(), ERRORS_SHOWN);
	}

	/** Continues a failed import, or starts one that never got the chance. */
	void retry(CurrentUser user, long id) {
		load(user, id);
		this.jobs.findLatest(ImportJob.NAME, parameters(id))
			.ifPresentOrElse((run) -> this.jobs.restart(run.id()),
					() -> this.jobs.start(ImportJob.NAME, parameters(id)));
	}

	private DataImport load(CurrentUser user, long id) {
		return this.imports.find(user.companyId(), id)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Import " + id + " not found"));
	}

	private ImportResponse toResponse(DataImport source) {
		JobRun.Status status = this.jobs.findLatest(ImportJob.NAME, parameters(source.id()))
			.map(JobRun::status)
			.orElse(JobRun.Status.FAILED);
		return new ImportResponse(source.id(), source.type(), source.fileName(), source.createdAt(), status,
				source.added(), source.alreadyThere(), source.rejected());
	}

	private static JobParameters parameters(long id) {
		return new JobParametersBuilder().addLong(ImportJob.IMPORT_ID, id).toJobParameters();
	}

}
