package com.terrawatch.assistant;

import java.lang.Character.UnicodeScript;
import java.util.regex.Pattern;

import com.terrawatch.messages.AlertFacts;

/**
 * Checks a message from the AI before anybody sees it. A wrong time could hurt someone,
 * and a language model cannot promise that it copied a number correctly. Plain code can
 * check that. It cannot check whether the advice is good.
 */
final class MessageCheck {

	private static final int MAX_LENGTH = 800;

	private static final Pattern NUMBER = Pattern.compile("(?<!\\p{Nd})\\p{Nd}+(?!\\p{Nd})");

	private static final Pattern LINK = Pattern.compile("(?i)https?:|www\\.|@");

	private MessageCheck() {
	}

	/** @return what is wrong, or {@code null} if the message may be used */
	static String findProblem(AlertMessage message, AlertFacts alert) {
		String problem = findProblem(message.english(), AlertWords.english(alert), "20", UnicodeScript.LATIN);
		if (problem != null) {
			return "the English text " + problem;
		}
		problem = findProblem(message.bangla(), AlertWords.bangla(alert), "২০", UnicodeScript.BENGALI);
		return (problem != null) ? "the Bangla text " + problem : null;
	}

	private static String findProblem(String text, AlertWords facts, String minutes, UnicodeScript script) {
		if (text == null || text.isBlank() || text.length() > MAX_LENGTH) {
			return "is empty or too long";
		}
		if (LINK.matcher(text).find()) {
			return "contains a link or an address";
		}
		if (text.codePoints().filter(Character::isLetter).anyMatch((letter) -> isForeign(letter, script))) {
			return "is partly in another language";
		}
		int from = text.indexOf(facts.from());
		if (from < 0 || text.indexOf(facts.until(), from + facts.from().length()) < 0) {
			return "does not say when it starts and ends";
		}
		// Whatever is left after removing the times can only be the temperature or the advice to drink
		String rest = text.replace(facts.from(), " ").replace(facts.until(), " ");
		if (NUMBER.matcher(rest).results().noneMatch((number) -> number.group().equals(facts.feelsLike()))) {
			return "does not say how hot it feels";
		}
		if (NUMBER.matcher(rest)
			.results()
			.anyMatch((number) -> !number.group().equals(facts.feelsLike()) && !number.group().equals(minutes))) {
			return "contains a number that we did not give";
		}
		return null;
	}

	/** The C of °C is fine everywhere. */
	private static boolean isForeign(int letter, UnicodeScript script) {
		return letter != 'C' && UnicodeScript.of(letter) != script;
	}

}
