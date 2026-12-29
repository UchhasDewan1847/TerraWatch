package com.terrawatch.imports;

import java.util.List;

import jakarta.validation.ValidationException;

import org.springframework.batch.infrastructure.item.file.transform.FieldSet;

/** What is different for each type of import. */
interface RowHandler<T> {

	ImportType type();

	List<String> columns();

	/** @throws ValidationException with a reason the user can understand */
	T check(DataImport source, FieldSet row);

	/** @return how many rows were new */
	int addNew(DataImport source, List<T> rows);

	default void finished(DataImport source) {
	}

	static <E extends Enum<E>> E parseEnum(Class<E> type, FieldSet row, String column) {
		String value = row.readString(column).strip();
		for (E constant : type.getEnumConstants()) {
			if (constant.name().equalsIgnoreCase(value.replace(' ', '_'))) {
				return constant;
			}
		}
		throw new ValidationException(column + " must be one of " + List.of(type.getEnumConstants()));
	}

}
