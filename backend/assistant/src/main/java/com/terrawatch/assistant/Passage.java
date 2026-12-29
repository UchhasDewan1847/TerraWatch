package com.terrawatch.assistant;

/**
 * One section of the safety guidance.
 * @param url where to read more. The text itself is our own summary
 */
record Passage(String title, String section, String url, String text) {

	/** Includes the headings, because they often hold the words people search for. */
	String searchText() {
		return this.title + ": " + this.section + "\n" + this.text;
	}

}
