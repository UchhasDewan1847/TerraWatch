package com.terrawatch.risk;

import com.terrawatch.messages.HeatLevel;

/**
 * How hot it feels, from the US National Weather Service formula. It assumes shade and
 * light wind, so full sun feels hotter.
 *
 * @see <a href="https://www.wpc.ncep.noaa.gov/html/heatindex_equation.shtml">The formula</a>
 */
record HeatIndex(double fahrenheit) {

	/** Increase this when the formula changes, so old results can be told apart. */
	static final int RULE_VERSION = 1;

	static HeatIndex of(double temperatureC, double humidity) {
		double t = temperatureC * 9 / 5 + 32;
		double simple = 0.5 * (t + 61 + (t - 68) * 1.2 + humidity * 0.094);
		double average = (simple + t) / 2;
		return new HeatIndex((average < 80) ? average : fullFormula(t, humidity));
	}

	private static double fullFormula(double t, double rh) {
		double index = -42.379 + 2.04901523 * t + 10.14333127 * rh - 0.22475541 * t * rh - 0.00683783 * t * t
				- 0.05481717 * rh * rh + 0.00122874 * t * t * rh + 0.00085282 * t * rh * rh
				- 0.00000199 * t * t * rh * rh;
		if (rh < 13 && t >= 80 && t <= 112) {
			index -= (13 - rh) / 4 * Math.sqrt((17 - Math.abs(t - 95)) / 17);
		}
		else if (rh > 85 && t >= 80 && t <= 87) {
			index += (rh - 85) / 10 * ((87 - t) / 5);
		}
		return index;
	}

	double celsius() {
		return (this.fahrenheit - 32) * 5 / 9;
	}

	HeatLevel level() {
		return HeatLevel.of(this.fahrenheit);
	}

}
