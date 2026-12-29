package com.terrawatch.risk;

import com.terrawatch.messages.HeatLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class HeatIndexTests {

	/** Values from the National Weather Service heat index chart, in Fahrenheit. */
	@ParameterizedTest
	@CsvSource({ "80, 40, 80", "90, 70, 106", "100, 50, 118", "86, 90, 105", "96, 50, 108", "110, 40, 136" })
	void matchesThePublishedChart(double temperatureF, double humidity, double expectedF) {
		HeatIndex index = HeatIndex.of((temperatureF - 32) * 5 / 9, humidity);

		assertThat(index.fahrenheit()).isCloseTo(expectedF, within(1.0));
	}

	@Test
	void mildWeatherIsLowRisk() {
		assertThat(HeatIndex.of(20, 60).level()).isEqualTo(HeatLevel.LOW);
		assertThat(HeatIndex.of(-5, 90).level()).isEqualTo(HeatLevel.LOW);
	}

	@Test
	void humidityMakesTheSameTemperatureMoreDangerous() {
		assertThat(HeatIndex.of(34, 30).level()).isEqualTo(HeatLevel.EXTREME_CAUTION);
		assertThat(HeatIndex.of(34, 75).level()).isEqualTo(HeatLevel.DANGER);
	}

	@ParameterizedTest
	@CsvSource({ "79.9, LOW", "80, CAUTION", "90, EXTREME_CAUTION", "103, DANGER", "124.9, DANGER",
			"125, EXTREME_DANGER" })
	void levelsStartExactlyAtTheirLimit(double fahrenheit, HeatLevel expected) {
		assertThat(HeatLevel.of(fahrenheit)).isEqualTo(expected);
	}

}
