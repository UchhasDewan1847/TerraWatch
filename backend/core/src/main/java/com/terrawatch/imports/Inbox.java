package com.terrawatch.imports;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import com.terrawatch.identity.CompanyDirectory;
import jakarta.validation.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

/**
 * Decides what happens to a file from the drop folder. The folder decides the company, so
 * write access to a company's folder must be limited to that company's systems.
 */
@Component
class Inbox {

	private static final Logger log = LoggerFactory.getLogger(Inbox.class);

	private static final long MAX_BYTES = 5 * 1024 * 1024;

	private final Imports imports;

	private final CompanyDirectory companies;

	private final Path path;

	Inbox(Imports imports, CompanyDirectory companies, InboxProperties properties) {
		this.imports = imports;
		this.companies = companies;
		this.path = properties.path().toAbsolutePath();
	}

	File newFiles() {
		return this.path.resolve("new").toFile();
	}

	/**
	 * Starts the import and returns the folder the file belongs in now. Any other
	 * exception leaves the file where it is, so it is tried again.
	 */
	File accept(File file) {
		String company = file.getParentFile().getName();
		try {
			long id = this.imports.start(companyId(file, company), null, type(file), file.getName(), read(file));
			log.info("Import {} started for {}/{}", id, company, file.getName());
			return folder("done", company);
		}
		catch (ValidationException ex) {
			log.warn("Rejected {}/{}: {}", company, file.getName(), ex.getMessage());
			File rejected = folder("rejected", company);
			explain(rejected.toPath().resolve(file.getName() + ".reason.txt"), ex.getMessage());
			return rejected;
		}
	}

	private long companyId(File file, String folder) {
		boolean direct = newFiles().equals(file.getParentFile().getParentFile());
		if (!direct || !folder.matches("\\d{1,18}") || !this.companies.exists(Long.parseLong(folder))) {
			throw new ValidationException("Put the file in a folder named after the company id, such as new/1");
		}
		return Long.parseLong(folder);
	}

	private static ImportType type(File file) {
		String name = file.getName().toUpperCase(Locale.ROOT);
		for (ImportType type : ImportType.values()) {
			if (name.startsWith(type.name())) {
				return type;
			}
		}
		throw new ValidationException("The file name must start with sites or incidents");
	}

	private static byte[] read(File file) {
		if (file.length() > MAX_BYTES) {
			throw new ValidationException("The file is larger than 5 MB");
		}
		try {
			return Files.readAllBytes(file.toPath());
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private File folder(String outcome, String company) {
		return this.path.resolve(outcome).resolve(company).toFile();
	}

	private static void explain(Path target, String reason) {
		try {
			Files.createDirectories(target.getParent());
			Files.writeString(target, reason + System.lineSeparator());
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
