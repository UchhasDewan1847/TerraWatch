package com.terrawatch.coreapi;

import java.time.Instant;
import java.util.List;

/**
 * Temperatures without gaps in time. Years of hours are a lot of data, so the time is not
 * repeated for each of them.
 * @param start the hour of the first value, or nothing if there are no values
 * @param values one for each hour, {@code null} if unknown
 */
public record TemperatureSeries(Instant start, List<Double> values) {
}
