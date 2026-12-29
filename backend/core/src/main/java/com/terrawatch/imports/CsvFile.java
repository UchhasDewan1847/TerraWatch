package com.terrawatch.imports;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import jakarta.validation.ValidationException;

import org.springframework.batch.infrastructure.item.file.transform.DelimitedLineTokenizer;
import org.springframework.batch.infrastructure.item.file.transform.FieldSet;
import org.springframework.batch.infrastructure.item.file.transform.FlatFileFormatException;

/** CSV text with a header line. Accepts commas, or the semicolons Excel writes in much of Europe. */
record CsvFile(String text) {

	/** @throws ValidationException if this cannot be a CSV text file */
	static CsvFile read(byte[] content) {
		String text;
		try {
			// Strict decoding, because replacing unknown bytes would silently damage names
			text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
		}
		catch (CharacterCodingException ex) {
			throw new ValidationException("This is not a UTF-8 text file. In Excel, save it as \"CSV UTF-8\"");
		}
		if (text.indexOf('\0') >= 0) {
			throw new ValidationException("This is not a text file");
		}
		// Excel starts UTF-8 files with an invisible character
		return new CsvFile(text.startsWith("\uFEFF") ? text.substring(1) : text);
	}

	void requireColumns(List<String> required) {
		List<String> missing = required.stream().filter((column) -> !header().contains(column)).toList();
		if (!missing.isEmpty()) {
			throw new ValidationException("The first line must name the columns. Missing: " + String.join(", ", missing));
		}
		if (header().stream().distinct().count() != header().size()) {
			throw new ValidationException("The first line names a column twice");
		}
	}

	/** @throws ValidationException if the line does not fit the header */
	FieldSet parse(String line) {
		DelimitedLineTokenizer tokenizer = new DelimitedLineTokenizer(delimiter());
		tokenizer.setNames(header().toArray(String[]::new));
		try {
			return tokenizer.tokenize(line);
		}
		catch (FlatFileFormatException ex) {
			throw new ValidationException("expected " + header().size()
					+ " columns. If a value contains a comma or semicolon, put it in double quotes");
		}
	}

	private List<String> header() {
		return Arrays.stream(firstLine().split(delimiter(), -1))
			.map((name) -> name.replace("\"", "").strip().toLowerCase(Locale.ROOT))
			.toList();
	}

	private String delimiter() {
		return firstLine().contains(";") ? ";" : ",";
	}

	private String firstLine() {
		return this.text.lines().findFirst().orElse("");
	}

}
