package com.terrawatch.assistant;

import java.time.Instant;

import com.terrawatch.messages.AlertFacts;
import com.terrawatch.messages.HeatLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class MessageCheckTests {

	/** Monday 11:00 to 20:00 in Dhaka. */
	private static final AlertFacts ALERT = facts(HeatLevel.DANGER);

	private final AlertMessage fixed = FixedMessage.of(ALERT);

	@ParameterizedTest
	@EnumSource(HeatLevel.class)
	void acceptsTheFixedText(HeatLevel level) {
		assertThat(MessageCheck.findProblem(FixedMessage.of(facts(level)), facts(level))).isNull();
	}

	@Test
	void writesBanglaWithItsOwnDaysAndDigits() {
		assertThat(this.fixed.english()).contains("from Monday 11:00 to Monday 20:00", "44 °C");
		assertThat(this.fixed.bangla()).contains("সোমবার ১১:০০ থেকে সোমবার ২০:০০", "৪৪ ডিগ্রি");
	}

	@ParameterizedTest
	@CsvSource(textBlock = """
			Monday 11:00,     Monday 12:00,       does not say when
			Monday 20:00,     Monday 8 pm,        does not say when
			Monday 11:00,     Tuesday 11:00,      does not say when
			44 °C,            45 °C,              does not say how hot
			every 20 minutes, every 30 minutes,   a number that we did not give
			the shade,        the shade (38 °C),  a number that we did not give
			the shade,        the ছায়া,            another language
			the shade,        www.example.test,   a link
			""")
	void rejectsAChangedEnglishText(String original, String changed, String problem) {
		assertThat(MessageCheck.findProblem(
				new AlertMessage(this.fixed.english().replace(original, changed), this.fixed.bangla(), true), ALERT))
			.startsWith("the English text")
			.contains(problem);
	}

	@ParameterizedTest
	@CsvSource(textBlock = """
			সোমবার ২০:০০, সোমবার ২১:০০
			৪৪,           ৩৪
			৪৪,           44
			পানি,          water
			""")
	void rejectsAChangedBanglaText(String original, String changed) {
		assertThat(MessageCheck.findProblem(
				new AlertMessage(this.fixed.english(), this.fixed.bangla().replace(original, changed), true), ALERT))
			.startsWith("the Bangla text");
	}

	@Test
	void rejectsSwappedTimes() {
		String swapped = this.fixed.english()
			.replace("from Monday 11:00 to Monday 20:00", "from Monday 20:00 to Monday 11:00");
		assertThat(MessageCheck.findProblem(new AlertMessage(swapped, this.fixed.bangla(), true), ALERT)).isNotNull();
	}

	@Test
	void rejectsLongAndMissingTexts() {
		assertThat(MessageCheck.findProblem(new AlertMessage("Heat ".repeat(200), this.fixed.bangla(), true), ALERT))
			.isNotNull();
		assertThat(MessageCheck.findProblem(new AlertMessage(this.fixed.english(), null, true), ALERT)).isNotNull();
	}

	private static AlertFacts facts(HeatLevel level) {
		return new AlertFacts(1, 1, level, 44, Instant.parse("2026-05-04T05:00:00Z"),
				Instant.parse("2026-05-04T14:00:00Z"), "Asia/Dhaka");
	}

}
