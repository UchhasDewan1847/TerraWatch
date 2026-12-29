package com.terrawatch.imports;

import java.util.List;

import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class CsvFileTests {

	@Test
	void readsWhatExcelWritesInEurope() {
		CsvFile file = CsvFile.read("\uFEFFName;Note\r\nSevilla;\"hot; dry\"\r\n".getBytes(UTF_8));

		file.requireColumns(List.of("name", "note"));
		assertThat(file.parse("Sevilla;\"hot; dry\"").readString("note")).isEqualTo("hot; dry");
	}

	@Test
	void columnsCanBeInAnyOrder() {
		CsvFile file = new CsvFile("b,extra,a\n");

		file.requireColumns(List.of("a", "b"));
		assertThat(file.parse("2,x,1").readString("a")).isEqualTo("1");
	}

	@Test
	void namesTheMissingColumns() {
		assertRejected(() -> new CsvFile("a,b").requireColumns(List.of("a", "c", "d")), "Missing: c, d");
		assertRejected(() -> new CsvFile("").requireColumns(List.of("a")), "Missing: a");
		assertRejected(() -> new CsvFile("a,a").requireColumns(List.of("a")), "twice");
	}

	@Test
	void refusesFilesThatAreNotUtf8Text() {
		assertRejected(() -> CsvFile.read("Málaga".getBytes(ISO_8859_1)), "CSV UTF-8");
		assertRejected(() -> CsvFile.read(new byte[] { 'a', 0 }), "not a text file");
	}

	@Test
	void refusesALineWithTooFewValues() {
		assertRejected(() -> new CsvFile("a,b,c").parse("1,2"), "expected 3 columns");
	}

	private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, String reason) {
		assertThatExceptionOfType(ValidationException.class).isThrownBy(action).withMessageContaining(reason);
	}

}
