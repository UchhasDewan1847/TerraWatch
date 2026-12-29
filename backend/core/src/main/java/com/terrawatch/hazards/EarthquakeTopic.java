package com.terrawatch.hazards;

/** The live topic with earthquakes. It is public. */
final class EarthquakeTopic {

	static final String NAME = "/topic/earthquakes";

	private EarthquakeTopic() {
	}

	/**
	 * @param news whether it has just happened
	 */
	record Update(EarthquakeResponse earthquake, boolean news) {
	}

}
