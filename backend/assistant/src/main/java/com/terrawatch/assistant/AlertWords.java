package com.terrawatch.assistant;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DecimalStyle;
import java.util.Locale;

import com.terrawatch.messages.AlertFacts;

/** The facts of an alert as written in one language, in the time zone of the site. */
record AlertWords(String from, String until, String feelsLike) {

	private static final DateTimeFormatter ENGLISH = DateTimeFormatter.ofPattern("EEEE HH:mm", Locale.ENGLISH);

	private static final DecimalStyle BANGLA_DIGITS = DecimalStyle.STANDARD.withZeroDigit('০');

	private static final DateTimeFormatter BANGLA = DateTimeFormatter.ofPattern("EEEE HH:mm", Locale.of("bn", "BD"))
		.withDecimalStyle(BANGLA_DIGITS);

	static AlertWords english(AlertFacts alert) {
		return new AlertWords(format(alert.startsAt(), alert, ENGLISH), format(alert.endsAt(), alert, ENGLISH),
				String.valueOf(alert.feelsLikeC()));
	}

	static AlertWords bangla(AlertFacts alert) {
		StringBuilder feelsLike = new StringBuilder();
		String.valueOf(alert.feelsLikeC())
			.chars()
			.forEach((digit) -> feelsLike.append((char) (BANGLA_DIGITS.getZeroDigit() + digit - '0')));
		return new AlertWords(format(alert.startsAt(), alert, BANGLA), format(alert.endsAt(), alert, BANGLA),
				feelsLike.toString());
	}

	private static String format(Instant time, AlertFacts alert, DateTimeFormatter format) {
		return format.format(time.atZone(ZoneId.of(alert.timezone())));
	}

}
