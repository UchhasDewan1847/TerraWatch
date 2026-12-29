package com.terrawatch.imports;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;

import com.terrawatch.incidents.IncidentRegister;
import com.terrawatch.incidents.IncidentType;
import com.terrawatch.incidents.NewIncident;
import com.terrawatch.sites.SiteDirectory;
import com.terrawatch.sites.SiteInfo;
import jakarta.validation.ValidationException;

import org.springframework.batch.infrastructure.item.file.transform.FieldSet;
import org.springframework.stereotype.Component;

@Component
class IncidentRows implements RowHandler<NewIncident> {

	// Strict, because the default would quietly turn 31 June into 30 June
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
		.withResolverStyle(ResolverStyle.STRICT);

	private static final int EARLIEST_YEAR = 2000;

	private final IncidentRegister incidents;

	private final SiteDirectory sites;

	private final Clock clock;

	IncidentRows(IncidentRegister incidents, SiteDirectory sites, Clock clock) {
		this.incidents = incidents;
		this.sites = sites;
		this.clock = clock;
	}

	@Override
	public ImportType type() {
		return ImportType.INCIDENTS;
	}

	@Override
	public List<String> columns() {
		return List.of("reference", "site", "occurred_at", "type", "lost_days", "description");
	}

	@Override
	public NewIncident check(DataImport source, FieldSet row) {
		String siteName = text(row, "site", 1, 100);
		SiteInfo site = this.sites.findByName(source.companyId(), siteName)
			.orElseThrow(() -> new ValidationException("there is no site called " + siteName));
		return new NewIncident(text(row, "reference", 1, 50), site, time(row, site),
				RowHandler.parseEnum(IncidentType.class, row, "type"), lostDays(row),
				text(row, "description", 0, 1000));
	}

	@Override
	public int addNew(DataImport source, List<NewIncident> rows) {
		return this.incidents.addNew(source.companyId(), source.id(), rows);
	}

	@Override
	public void finished(DataImport source) {
		this.incidents.importFinished(source.companyId(), source.id());
	}

	/** Old records use the clock on the wall, so the site's time zone decides the real moment. */
	private Instant time(FieldSet row, SiteInfo site) {
		LocalDateTime local;
		try {
			local = LocalDateTime.parse(row.readString("occurred_at").strip().replace('T', ' '), TIME);
		}
		catch (DateTimeParseException ex) {
			throw new ValidationException("occurred_at must look like 2024-05-31 14:30");
		}
		Instant moment = local.atZone(ZoneId.of(site.timezone())).toInstant();
		if (local.getYear() < EARLIEST_YEAR || moment.isAfter(this.clock.instant())) {
			throw new ValidationException("occurred_at must be between the year " + EARLIEST_YEAR + " and now");
		}
		return moment;
	}

	private static int lostDays(FieldSet row) {
		String value = row.readString("lost_days").strip();
		if (!value.matches("\\d{1,4}")) {
			throw new ValidationException("lost_days must be a whole number, 0 or more");
		}
		return Integer.parseInt(value);
	}

	private static String text(FieldSet row, String column, int min, int max) {
		String value = row.readString(column).strip();
		if (value.length() < min) {
			throw new ValidationException(column + " must not be empty");
		}
		if (value.length() > max) {
			throw new ValidationException(column + " must have at most " + max + " characters");
		}
		return value;
	}

}
