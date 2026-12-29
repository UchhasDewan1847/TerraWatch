package com.terrawatch.messages;

/**
 * Heat risk levels published by the US National Weather Service, with the heat index in
 * degrees Fahrenheit at which each one starts.
 */
public enum HeatLevel {

	LOW(Double.NEGATIVE_INFINITY), CAUTION(80), EXTREME_CAUTION(90), DANGER(103), EXTREME_DANGER(125);

	private final double fromFahrenheit;

	HeatLevel(double fromFahrenheit) {
		this.fromFahrenheit = fromFahrenheit;
	}

	public static HeatLevel of(double heatIndexFahrenheit) {
		HeatLevel result = LOW;
		for (HeatLevel level : values()) {
			if (heatIndexFahrenheit >= level.fromFahrenheit) {
				result = level;
			}
		}
		return result;
	}

	public boolean isAtLeast(HeatLevel other) {
		return compareTo(other) >= 0;
	}

	public String label() {
		String words = name().replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
		return Character.toUpperCase(words.charAt(0)) + words.substring(1);
	}

}
