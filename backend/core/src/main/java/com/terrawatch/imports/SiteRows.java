package com.terrawatch.imports;

import java.util.Arrays;
import java.util.List;

import com.terrawatch.messages.HeatLevel;
import com.terrawatch.sites.SiteImporter.CheckedSite;
import com.terrawatch.sites.SiteImporter;
import jakarta.validation.ValidationException;

import org.springframework.batch.infrastructure.item.file.transform.FieldSet;
import org.springframework.stereotype.Component;

@Component
class SiteRows implements RowHandler<CheckedSite> {

	private final SiteImporter sites;

	SiteRows(SiteImporter sites) {
		this.sites = sites;
	}

	@Override
	public ImportType type() {
		return ImportType.SITES;
	}

	@Override
	public List<String> columns() {
		return List.of("name", "latitude", "longitude", "timezone", "alert_level", "contacts");
	}

	@Override
	public CheckedSite check(DataImport source, FieldSet row) {
		List<String> contacts = Arrays.stream(row.readString("contacts").split("\\s+"))
			.filter((email) -> !email.isBlank())
			.toList();
		return this.sites.check(source.companyId(), row.readString("name"), number(row, "latitude"),
				number(row, "longitude"), row.readString("timezone"),
				RowHandler.parseEnum(HeatLevel.class, row, "alert_level"), contacts);
	}

	@Override
	public int addNew(DataImport source, List<CheckedSite> rows) {
		return this.sites.addNew(source.companyId(), rows);
	}

	private static double number(FieldSet row, String column) {
		String value = row.readString(column).strip();
		// Checked first, because Java would also accept values such as NaN and 0x1p3
		if (!value.matches("[+-]?\\d{1,3}(\\.\\d+)?")) {
			throw new ValidationException(column + " must be a number such as 23.81");
		}
		return Double.parseDouble(value);
	}

}
