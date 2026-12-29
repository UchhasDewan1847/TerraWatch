package com.terrawatch.assistant;

import java.util.List;

/**
 * @param text written by Claude, only if the status is {@code ANSWERED}
 * @param sources what the answer is based on, or else the sections that come closest
 */
record Answer(Status status, String text, List<Source> sources) {

	enum Status {

		ANSWERED,

		/** Claude found no answer in the guidance. */
		NOT_COVERED,

		/** Claude is switched off, over its limit or not reachable. */
		SECTIONS_ONLY

	}

	record Source(String title, String section, String url, String text) {

		static Source of(Passage passage, String text) {
			return new Source(passage.title(), passage.section(), passage.url(), text);
		}

	}

}
