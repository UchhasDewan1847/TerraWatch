package com.terrawatch.imports;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ImportRepository {

	private static final String SELECT = """
			select id, company_id, type, file_name, created_at, added, already_there,
			       (select count(*) from import_error e where e.import_id = i.id) as rejected
			from data_import i
			""";

	private final JdbcClient jdbc;

	private final Clock clock;

	ImportRepository(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/**
	 * Keeps the whole file in the database, so a restart after a crash still has it.
	 * @param createdBy empty when another system delivered the file
	 */
	long add(long companyId, Long createdBy, ImportType type, String fileName, CsvFile file) {
		return this.jdbc.sql("""
				insert into data_import (company_id, created_by, type, file_name, content, created_at)
				values (?, ?, ?, ?, ?, ?) returning id
				""")
			.params(companyId, createdBy, type.name(), fileName, file.text(),
					this.clock.instant().atOffset(ZoneOffset.UTC))
			.query(Long.class)
			.single();
	}

	DataImport get(long id) {
		return this.jdbc.sql(SELECT + "where id = ?").param(id).query(DataImport.class).single();
	}

	Optional<DataImport> find(long companyId, long id) {
		return this.jdbc.sql(SELECT + "where company_id = ? and id = ?")
			.params(companyId, id)
			.query(DataImport.class)
			.optional();
	}

	List<DataImport> findLatest(long companyId, int limit) {
		return this.jdbc.sql(SELECT + "where company_id = ? order by id desc limit ?")
			.params(companyId, limit)
			.query(DataImport.class)
			.list();
	}

	CsvFile content(long id) {
		return new CsvFile(
				this.jdbc.sql("select content from data_import where id = ?").param(id).query(String.class).single());
	}

	/** Runs in the same transaction as the rows, so the numbers always match the data. */
	void count(long id, int added, int alreadyThere) {
		this.jdbc.sql("update data_import set added = added + ?, already_there = already_there + ? where id = ?")
			.params(added, alreadyThere, id)
			.update();
	}

	void addError(long id, int line, String reason) {
		this.jdbc.sql("insert into import_error (import_id, line, reason) values (?, ?, ?) on conflict do nothing")
			.params(id, line, reason.substring(0, Math.min(reason.length(), 500)))
			.update();
	}

	List<RowError> findErrors(long id, int limit) {
		return this.jdbc.sql("select line, reason from import_error where import_id = ? order by line limit ?")
			.params(id, limit)
			.query(RowError.class)
			.list();
	}

	/** The file can contain personal data, and nobody needs it after the import. */
	void removeContent(long id) {
		this.jdbc.sql("update data_import set content = null where id = ?").param(id).update();
	}

	record RowError(int line, String reason) {
	}

}
