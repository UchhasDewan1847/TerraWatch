package com.terrawatch.risk;

import java.time.Instant;

import com.terrawatch.messages.HeatLevel;
import com.terrawatch.messages.WeatherHour;

/** The weather of one hour and what it means for people. */
public record HourlyRisk(Instant hour, double temperatureC, double humidity, double heatIndexC, HeatLevel level) {

	public static HourlyRisk from(WeatherHour weather) {
		HeatIndex index = HeatIndex.of(weather.temperatureC(), weather.humidity());
		return new HourlyRisk(weather.hour(), weather.temperatureC(), weather.humidity(), index.celsius(),
				index.level());
	}

}
