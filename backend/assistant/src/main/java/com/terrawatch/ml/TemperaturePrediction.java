package com.terrawatch.ml;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonAlias;

public record TemperaturePrediction(List<Hour> hours, Score score) {

	/**
	 * @param low together with {@code high}, the range that holds the real value in
	 * about 8 of 10 cases
	 * @param yesterday the same hour one day earlier
	 */
	public record Hour(Instant time, double temperature, double low, double high, double yesterday) {
	}

	/**
	 * Average errors in degrees over a test year that the model had not seen.
	 * @param yesterday the error of the guess "like yesterday"
	 * @param usual the error of the guess "as usual at this time of the year"
	 * @param insideRange the share of real values inside the predicted range
	 */
	public record Score(int days, double model, double yesterday, double usual,
			@JsonAlias("inside_range") double insideRange) {
	}

}
