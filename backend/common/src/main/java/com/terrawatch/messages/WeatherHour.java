package com.terrawatch.messages;

import java.time.Instant;

/** One hour of a weather forecast. */
public record WeatherHour(Instant hour, double temperatureC, double humidity) {
}
